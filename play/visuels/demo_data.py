#!/usr/bin/env python3
"""Fills a copy of the app database with invented data for the store screenshots.

Usage: demo_data.py user.db   (replaces everything in it; dates are relative to today)
"""
import datetime as dt
import sqlite3
import sys

TODAY = dt.date.today()
START = (TODAY.replace(day=1) - dt.timedelta(days=1)).replace(day=1)  # first day of last month

# name, icon, unit, packaging, per lot, stock left (None: not tracked), rhythm, times [(time, quantity)]
# rhythm: ("DAY" | "WEEK" | "MONTH", interval, days until the next one)
ITEMS = [
    ("Croquettes du chat", "cat", "portion", "sac", 40, 9, ("DAY", 1, 0), [("08:00", 1), ("18:30", 1)]),
    ("Dosettes de café", "coffee", "dosette", "paquet", 36, 48, ("DAY", 1, 0), [("21:00", 1)]),
    ("Plantes du salon", "watering", "", None, None, None, ("DAY", 3, 1), [("11:00", None)]),
    ("Filtre de la carafe", "water_filter", "filtre", "boîte", 3, 2, ("WEEK", 4, 0), [("19:00", 1)]),
    ("Bac de recyclage", "recycling", "", None, None, None, ("WEEK", 1, 0), [("20:30", None)]),
    ("Lentilles", "eye", "paire", "boîte", 6, 5, ("WEEK", 2, 5), [("22:00", 1)]),
    ("Détartrer la cafetière", "coffee_maker", "", None, None, None, ("MONTH", 2, 9), [("10:00", None)]),
    ("Pression des pneus", "tire", "", None, None, None, ("MONTH", 1, 16), [("10:00", None)]),
]
# Today's answers; what is absent is waiting or still to come
TODAY_DONE = {("Croquettes du chat", "08:00")}


def millis(day, time):
    return int(dt.datetime.combine(day, dt.time.fromisoformat(time)).timestamp() * 1000)


def months_before(day, n):
    month = day.year * 12 + day.month - 1 - n
    return dt.date(month // 12, month % 12 + 1, min(day.day, 28))


def dates(unit, interval, offset):
    """Occurrence dates from START to today, and the anchor date."""
    anchor = TODAY + dt.timedelta(days=offset)
    found, k = [], 0
    while True:
        if unit == "MONTH":
            day = months_before(anchor, k * interval)
        else:
            day = anchor - dt.timedelta(days=k * interval * (7 if unit == "WEEK" else 1))
        if day < START:
            return found, (found[-1] if found else anchor)
        if day <= TODAY:
            found.append(day)
        k += 1


def main(path):
    db = sqlite3.connect(path)
    for table in ("stock_movement", "occurrence", "schedule_time", "schedule", "item"):
        db.execute(f"DELETE FROM {table}")
    db.execute("DELETE FROM sqlite_sequence")
    count = 0
    for name, icon, unit, packaging, lot, left, (kind, interval, offset), times in ITEMS:
        item = db.execute(
            "INSERT INTO item (name, type, unit, packaging, units_per_package, track_stock, threshold_days, archived, icon)"
            " VALUES (?, '', ?, ?, ?, ?, 7, 0, ?)",
            (name, unit, packaging, lot, left is not None, icon)).lastrowid
        days, anchor = dates(kind, interval, offset)
        schedule = db.execute(
            "INSERT INTO schedule (item_id, recurrence, interval, interval_unit, weekdays, start_date, active)"
            " VALUES (?, 'PERIODIC', ?, ?, 0, ?, 1)", (item, interval, kind, anchor.isoformat())).lastrowid
        used = 0
        for time, quantity in times:
            slot = db.execute("INSERT INTO schedule_time (schedule_id, time, quantity) VALUES (?, ?, ?)",
                              (schedule, time, quantity)).lastrowid
            for day in sorted(days):
                if day == TODAY and (name, time) not in TODAY_DONE:
                    continue
                count += 1
                status = "DONE"
                if day < TODAY - dt.timedelta(days=1):
                    status = "MISSED" if count % 47 == 0 else "SKIPPED" if count % 31 == 0 else "DONE"
                row = db.execute(
                    "INSERT INTO occurrence (item_id, schedule_time_id, scheduled_date, scheduled_time, status, quantity,"
                    " timestamp) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    (item, slot, day.isoformat(), time, status, quantity, millis(day, time))).lastrowid
                if status == "DONE" and left is not None:
                    used += quantity
                    db.execute(
                        "INSERT INTO stock_movement (item_id, delta, type, timestamp, occurrence_id)"
                        " VALUES (?, ?, 'CONSUMPTION', ?, ?)", (item, -quantity, millis(day, time), row))
        if left is not None:
            db.execute("INSERT INTO stock_movement (item_id, delta, type, timestamp) VALUES (?, ?, 'PURCHASE', ?)",
                       (item, left + used, millis(START, "09:00")))
    db.commit()
    db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    db.close()


if __name__ == "__main__":
    main(sys.argv[1])
