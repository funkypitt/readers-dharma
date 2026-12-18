#!/usr/bin/env python3
"""
Fetch the full Dharma Seed catalogue from https://www.dharmaseed.org/api/1/
and build the pre-seeded offline SQLite + FTS4 database (assets/dharmaseed.db.gz).
"""

import concurrent.futures
import gzip
import json
import os
import shutil
import sqlite3
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

API_BASE = "https://www.dharmaseed.org/api/1"
USER_AGENT = "Readers-Dharma/1.0"
BATCH_SIZE = 500
WORKERS = 6


def api_post(endpoint: str, form: dict, retries: int = 4) -> dict:
    url = f"{API_BASE}/{endpoint}/"
    data = urllib.parse.urlencode(form).encode("utf-8")
    for attempt in range(retries):
        try:
            req = urllib.request.Request(
                url,
                data=data,
                headers={
                    "User-Agent": USER_AGENT,
                    "Content-Type": "application/x-www-form-urlencoded",
                },
                method="POST",
            )
            with urllib.request.urlopen(req, timeout=45) as resp:
                raw = resp.read().decode("utf-8")
                return json.loads(raw)
        except Exception as exc:
            if attempt + 1 == retries:
                raise
            time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(f"Failed POST {url}")


def fetch_endpoint(endpoint: str) -> tuple[str, dict[int, dict]]:
    t0 = time.time()
    head = api_post(endpoint, {"detail": "0"})
    edition = head.get("edition", "")
    ids = sorted((int(x) for x in head.get("items", [])), reverse=True)
    print(f"[{endpoint}] edition={edition!r}, count={len(ids)}", flush=True)

    batches = [ids[i : i + BATCH_SIZE] for i in range(0, len(ids), BATCH_SIZE)]
    items: dict[int, dict] = {}

    def fetch_batch(batch_idx: int, batch: list[int]) -> dict[str, dict]:
        joined = ",".join(str(x) for x in batch)
        res = api_post(endpoint, {"detail": "1", "items": joined})
        raw_items = res.get("items", {})
        return raw_items if isinstance(raw_items, dict) else {}

    done = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=WORKERS) as pool:
        futures = {
            pool.submit(fetch_batch, idx, b): idx for idx, b in enumerate(batches)
        }
        for fut in concurrent.futures.as_completed(futures):
            got = fut.result()
            for k, v in got.items():
                if isinstance(v, dict):
                    items[int(k)] = v
            done += 1
            if done % 10 == 0 or done == len(batches):
                print(
                    f"  [{endpoint}] {done}/{len(batches)} batches ({len(items)} items, {time.time() - t0:.1f}s)",
                    flush=True,
                )
    return edition, items


def parse_rec_sec(item: dict) -> int:
    sec = item.get("recording_date_in_seconds")
    if isinstance(sec, (int, float)) and sec > 0:
        return int(sec)
    rec = (item.get("rec_date") or "").strip()
    if rec:
        for fmt in ("%Y-%m-%d %H:%M:%S", "%Y-%m-%d"):
            try:
                dt = datetime.strptime(rec[:19] if " " in fmt else rec[:10], fmt)
                return int(dt.replace(tzinfo=timezone.utc).timestamp())
            except ValueError:
                pass
    return 0


def clean_str(val) -> str:
    if val is None:
        return ""
    return str(val).strip()


def build_database(out_db: Path) -> None:
    ed_teachers, teachers = fetch_endpoint("teachers")
    ed_venues, venues = fetch_endpoint("venues")
    ed_retreats, retreats = fetch_endpoint("retreats")
    ed_talks, talks = fetch_endpoint("talks")

    if out_db.exists():
        out_db.unlink()
    out_db.parent.mkdir(parents=True, exist_ok=True)

    conn = sqlite3.connect(str(out_db))
    cur = conn.cursor()
    cur.executescript(
        """
        PRAGMA journal_mode = OFF;
        PRAGMA synchronous = OFF;
        PRAGMA page_size = 4096;

        CREATE TABLE meta (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        );

        CREATE TABLE teachers (
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL,
            bio TEXT NOT NULL DEFAULT '',
            website TEXT NOT NULL DEFAULT '',
            donation_url TEXT NOT NULL DEFAULT '',
            photo TEXT NOT NULL DEFAULT '',
            monastic INTEGER NOT NULL DEFAULT 0,
            is_public INTEGER NOT NULL DEFAULT 1,
            talk_count INTEGER NOT NULL DEFAULT 0,
            latest_rec_sec INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE venues (
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL,
            code TEXT NOT NULL DEFAULT '',
            location TEXT NOT NULL DEFAULT '',
            description TEXT NOT NULL DEFAULT '',
            website TEXT NOT NULL DEFAULT '',
            has_view INTEGER NOT NULL DEFAULT 0,
            talk_count INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE retreats (
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL,
            description TEXT NOT NULL DEFAULT '',
            venue_id INTEGER NOT NULL DEFAULT 0,
            start_date TEXT NOT NULL DEFAULT '',
            end_date TEXT NOT NULL DEFAULT '',
            talk_count INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE talks (
            id INTEGER PRIMARY KEY,
            title TEXT NOT NULL,
            description TEXT NOT NULL DEFAULT '',
            teacher_id INTEGER NOT NULL DEFAULT 0,
            teacher_name TEXT NOT NULL DEFAULT '',
            co_teachers TEXT NOT NULL DEFAULT '',
            venue_id INTEGER NOT NULL DEFAULT 0,
            venue_name TEXT NOT NULL DEFAULT '',
            retreat_id INTEGER NOT NULL DEFAULT 0,
            retreat_name TEXT NOT NULL DEFAULT '',
            language_id INTEGER NOT NULL DEFAULT 1,
            recording_type TEXT NOT NULL DEFAULT 'Talk',
            rec_date TEXT NOT NULL DEFAULT '',
            rec_sec INTEGER NOT NULL DEFAULT 0,
            duration_sec INTEGER NOT NULL DEFAULT 0,
            audio_url TEXT NOT NULL DEFAULT ''
        );

        CREATE TABLE talk_teachers (
            talk_id INTEGER NOT NULL,
            teacher_id INTEGER NOT NULL,
            PRIMARY KEY (talk_id, teacher_id)
        );
        """
    )

    teacher_names = {
        tid: clean_str(t.get("name")) for tid, t in teachers.items()
    }
    venue_names = {
        vid: clean_str(v.get("name")) for vid, v in venues.items()
    }
    retreat_names = {
        rid: clean_str(r.get("name")) for rid, r in retreats.items()
    }

    for tid, t in teachers.items():
        name = teacher_names.get(tid, "")
        if not name:
            continue
        cur.execute(
            """
            INSERT INTO teachers(id, name, bio, website, donation_url, photo, monastic, is_public)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                tid,
                name,
                clean_str(t.get("bio")),
                clean_str(t.get("website")),
                clean_str(t.get("donation_url")),
                clean_str(t.get("photo")),
                1 if t.get("monastic") else 0,
                1 if t.get("public", True) else 0,
            ),
        )

    for vid, v in venues.items():
        name = venue_names.get(vid, "")
        if not name:
            continue
        cur.execute(
            """
            INSERT INTO venues(id, name, code, location, description, website, has_view)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (
                vid,
                name,
                clean_str(v.get("venue_code")),
                clean_str(v.get("location")),
                clean_str(v.get("description")),
                clean_str(v.get("website")),
                1 if v.get("has_venue_view") else 0,
            ),
        )

    for rid, r in retreats.items():
        name = retreat_names.get(rid, "")
        if not name:
            continue
        cur.execute(
            """
            INSERT INTO retreats(id, name, description, venue_id, start_date, end_date)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            (
                rid,
                name,
                clean_str(r.get("description")),
                int(r.get("venue_id") or 0),
                clean_str(r.get("start_date"))[:10],
                clean_str(r.get("end_date"))[:10],
            ),
        )

    talk_rows = []
    tt_rows = []
    for talk_id, tk in talks.items():
        audio_url = clean_str(tk.get("audio_url"))
        title = clean_str(tk.get("title"))
        if not title or not audio_url:
            continue
        primary_tid = int(tk.get("teacher_id") or 0)
        raw_tlist = tk.get("teachers") or []
        all_tids = []
        if primary_tid > 0:
            all_tids.append(primary_tid)
        for x in raw_tlist:
            try:
                xi = int(x)
                if xi > 0 and xi not in all_tids:
                    all_tids.append(xi)
            except (TypeError, ValueError):
                pass
        if not primary_tid and all_tids:
            primary_tid = all_tids[0]

        t_names = [teacher_names[x] for x in all_tids if teacher_names.get(x)]
        teacher_display = ", ".join(t_names) if t_names else teacher_names.get(primary_tid, "")
        co_t = ",".join(str(x) for x in all_tids[1:]) if len(all_tids) > 1 else ""

        vid = int(tk.get("venue_id") or 0)
        rid = int(tk.get("retreat_id") or 0)
        lang_id = int(tk.get("language_id") or 1)
        rec_type = clean_str(tk.get("recording_type")) or "Talk"
        rec_date = clean_str(tk.get("rec_date"))[:10]
        rec_sec = parse_rec_sec(tk)
        dur_min = tk.get("duration_in_minutes") or 0.0
        try:
            dur_sec = max(0, int(round(float(dur_min) * 60)))
        except (TypeError, ValueError):
            dur_sec = 0

        talk_rows.append(
            (
                talk_id,
                title,
                clean_str(tk.get("description")),
                primary_tid,
                teacher_display,
                co_t,
                vid,
                venue_names.get(vid, ""),
                rid,
                retreat_names.get(rid, ""),
                lang_id,
                rec_type,
                rec_date,
                rec_sec,
                dur_sec,
                audio_url,
            )
        )
        for x in all_tids:
            tt_rows.append((talk_id, x))

    cur.executemany(
        """
        INSERT INTO talks(
            id, title, description, teacher_id, teacher_name, co_teachers,
            venue_id, venue_name, retreat_id, retreat_name,
            language_id, recording_type, rec_date, rec_sec, duration_sec, audio_url
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        talk_rows,
    )
    cur.executemany(
        "INSERT OR IGNORE INTO talk_teachers(talk_id, teacher_id) VALUES (?, ?)",
        tt_rows,
    )

    print("Creating indexes and updating aggregate counts...", flush=True)
    cur.executescript(
        """
        CREATE INDEX idx_talks_rec_sec ON talks(rec_sec DESC);
        CREATE INDEX idx_talks_teacher ON talks(teacher_id, rec_sec DESC);
        CREATE INDEX idx_talks_retreat ON talks(retreat_id, rec_sec ASC);
        CREATE INDEX idx_talks_venue ON talks(venue_id, rec_sec DESC);
        CREATE INDEX idx_talks_lang ON talks(language_id, rec_sec DESC);
        CREATE INDEX idx_talks_type ON talks(recording_type, rec_sec DESC);
        CREATE INDEX idx_tt_teacher ON talk_teachers(teacher_id);

        UPDATE teachers SET
            talk_count = COALESCE((SELECT COUNT(*) FROM talk_teachers tt WHERE tt.teacher_id = teachers.id), 0),
            latest_rec_sec = COALESCE((
                SELECT MAX(t.rec_sec) FROM talks t
                JOIN talk_teachers tt ON tt.talk_id = t.id
                WHERE tt.teacher_id = teachers.id
            ), 0);

        UPDATE venues SET
            talk_count = COALESCE((SELECT COUNT(*) FROM talks t WHERE t.venue_id = venues.id), 0);

        UPDATE retreats SET
            talk_count = COALESCE((SELECT COUNT(*) FROM talks t WHERE t.retreat_id = retreats.id), 0);

        CREATE VIRTUAL TABLE talks_fts USING fts4(
            content="talks",
            title,
            description,
            teacher_name,
            retreat_name,
            tokenize=unicode61 "remove_diacritics=1"
        );
        INSERT INTO talks_fts(talks_fts) VALUES('rebuild');
        INSERT INTO talks_fts(talks_fts) VALUES('optimize');
        """
    )

    now_ms = str(int(time.time() * 1000))
    meta_rows = [
        ("edition_teachers", ed_teachers),
        ("edition_venues", ed_venues),
        ("edition_retreats", ed_retreats),
        ("edition_talks", ed_talks),
        ("last_sync_ms", now_ms),
    ]
    cur.executemany("INSERT INTO meta(key, value) VALUES (?, ?)", meta_rows)
    conn.commit()
    cur.execute("VACUUM")
    conn.close()

    gz_path = out_db.with_suffix(".db.pack")
    with open(out_db, "rb") as f_in, gzip.open(gz_path, "wb", compresslevel=9) as f_out:
        shutil.copyfileobj(f_in, f_out)

    raw_mb = out_db.stat().st_size / (1024 * 1024)
    gz_mb = gz_path.stat().st_size / (1024 * 1024)
    print(f"Done! {out_db} = {raw_mb:.2f} MB, {gz_path} = {gz_mb:.2f} MB", flush=True)


if __name__ == "__main__":
    target = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[1] / "app/src/main/assets/dharmaseed.db"
    build_database(target)
