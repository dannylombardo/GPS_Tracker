"""Fills a freshly created app database with a couple of months of demo drives and
fill-ups, so the screenshot run shows real-looking screens. Run on the CI machine
against a copy pulled from the emulator: python3 seed.py gps_tracker.db"""
import math
import random
import sqlite3
import sys
import time

random.seed(7)
db = sqlite3.connect(sys.argv[1])
c = db.cursor()

if not c.execute("SELECT id FROM cars").fetchall():
    c.execute("INSERT INTO cars (name) VALUES ('My car')")
car_id = c.execute("SELECT id FROM cars ORDER BY id LIMIT 1").fetchone()[0]
c.execute("UPDATE cars SET name = 'Golf GTI' WHERE id = ?", (car_id,))

now_ms = int(time.time() * 1000)
DAY = 86_400_000
HOME = (45.5017, -73.5673)


def drive(start_ms, minutes, heading, top_kmh, mine=True):
    """A drive that leaves home along a gently curving road and speeds up and slows down."""
    seconds = minutes * 60
    step = 4
    lat, lon = HOME
    lat += random.uniform(-0.01, 0.01)
    lon += random.uniform(-0.01, 0.01)
    points = []
    dist = 0.0
    top = 0.0
    for i in range(0, seconds + 1, step):
        f = i / seconds
        # Slow at both ends and at a few lights, fast in the middle.
        base = math.sin(math.pi * f) ** 0.6 * top_kmh
        lights = 1 - 0.85 * max(0.0, math.cos(f * 6 * math.pi)) ** 8
        kmh = max(0.0, base * lights + random.uniform(-3, 3))
        ms = kmh / 3.6
        top = max(top, ms)
        d = ms * step
        dist += d
        h = heading + 0.6 * math.sin(f * 5)
        lat += d * math.cos(h) / 111_320
        lon += d * math.sin(h) / (111_320 * math.cos(math.radians(lat)))
        points.append((start_ms + i * 1000, lat, lon, 5.0, ms))
    end_ms = start_ms + seconds * 1000
    c.execute(
        "INSERT INTO trips (startTime, endTime, distanceMeters, topSpeedMetersPerSecond, isMine, carId, isManual, isRoundTrip)"
        " VALUES (?, ?, ?, ?, ?, ?, 0, 0)",
        (start_ms, end_ms, dist, top, 1 if mine else 0, car_id),
    )
    trip_id = c.lastrowid
    c.executemany(
        "INSERT INTO route_points (tripId, time, latitude, longitude, accuracyMeters, speedMetersPerSecond) VALUES (?, ?, ?, ?, ?, ?)",
        [(trip_id, *p) for p in points],
    )


def midnight(days_ago):
    t = time.localtime(time.time() - days_ago * 86400)
    return int(time.mktime((t.tm_year, t.tm_mon, t.tm_mday, 0, 0, 0, 0, 0, -1)) * 1000)


# Today: a commute in and a run to the shops; earlier days: a few drives each.
today = midnight(0)
for hour, minutes, heading, top in [(7.8, 24, 0.9, 95), (12.4, 11, 2.6, 60)]:
    start = today + int(hour * 3_600_000)
    if start + minutes * 60_000 < now_ms:
        drive(start, minutes, heading, top)
if not c.execute("SELECT 1 FROM trips WHERE startTime >= ?", (today,)).fetchone():
    drive(now_ms - 40 * 60_000, 22, 0.9, 95)

for days_ago in range(1, 64):
    day = midnight(days_ago)
    for _ in range(random.choice([1, 2, 2, 3])):
        hour = random.uniform(7, 20)
        drive(day + int(hour * 3_600_000), random.randint(9, 35), random.uniform(0, 6.28),
              random.choice([55, 70, 90, 105, 115]), mine=random.random() > 0.08)

stations = ["Shell", "Petro-Canada", "Esso", "Ultramar", "Costco"]
for days_ago in range(60, 0, -9):
    t = midnight(days_ago) + int(random.uniform(8, 19) * 3_600_000)
    c.execute(
        "INSERT INTO fuel_ups (time, litres, pricePerLitre, isFullTank, stationName, carId) VALUES (?, ?, ?, ?, ?, ?)",
        (t, round(random.uniform(34, 46), 2), round(random.uniform(1.55, 1.72), 3), 1, random.choice(stations), car_id),
    )

db.commit()
c.execute("PRAGMA wal_checkpoint(TRUNCATE)")
c.execute("PRAGMA journal_mode=DELETE")
db.close()
print("seeded")
