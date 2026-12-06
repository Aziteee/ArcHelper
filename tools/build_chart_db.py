#!/usr/bin/env python3
"""Fetch Arcaea songlist, constants.json, and chartmeta.json from SmartRTE and emit arc_charts.json."""

import json
import os
import sqlite3
import urllib.request

BASE = "https://raw.githubusercontent.com/SmartRTE/SmartRTE.github.io/main/json/"
DIFF_BY_CLASS = {0: "PST", 1: "PRS", 2: "FTR", 3: "BYD", 4: "ETR"}


def fetch_json(name: str):
    req = urllib.request.Request(BASE + name, headers={"User-Agent": "ArcHelper-Builder/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def collect_unique_strings(mapping: dict | None) -> list[str]:
    if not mapping:
        return []
    seen = set()
    out = []
    # Prefer English first if present
    if "en" in mapping and isinstance(mapping["en"], str) and mapping["en"].strip():
        v = mapping["en"].strip()
        seen.add(v)
        out.append(v)
    for k, val in mapping.items():
        if k.endswith("_dialog"):
            continue
        if isinstance(val, str):
            v = val.strip()
            if v and v not in seen:
                seen.add(v)
                out.append(v)
        elif isinstance(val, list):
            for item in val:
                if isinstance(item, str):
                    v = item.strip()
                    if v and v not in seen:
                        seen.add(v)
                        out.append(v)
    return out


def main():
    songlist_data = fetch_json("songlist")
    constants_data = fetch_json("constants.json")
    chartmeta_data = fetch_json("chartmeta.json")

    raw_songs = songlist_data.get("songs", [])
    constants_by_idx = constants_data.get("songConstants", {})
    chart_meta_by_idx = chartmeta_data.get("songChartInfo", {})

    songs_out = []
    chart_lookup = {}
    for song in raw_songs:
        idx = song.get("idx")
        song_id = song.get("id", "")
        if idx is None or not song_id:
            continue
        idx_str = str(idx)
        title_loc = song.get("title_localized") or {}
        base_title = title_loc.get("en") or next(iter(title_loc.values()), song_id)
        titles = collect_unique_strings(title_loc)
        search_titles = collect_unique_strings(song.get("search_title"))
        search_artists = collect_unique_strings(song.get("search_artist"))
        artist = (song.get("artist") or "").strip()

        const_map = constants_by_idx.get(idx_str, {})
        meta_row = chart_meta_by_idx.get(idx_str, {})
        notes_map = meta_row.get("notes") or {}

        charts_out = []
        for diff_obj in song.get("difficulties", []):
            rc = diff_obj.get("ratingClass")
            if rc is None:
                continue
            diff_key = "INS" if (rc == 3 and "INS" in const_map) else DIFF_BY_CLASS.get(rc)
            if not diff_key:
                continue

            const_val = const_map.get(diff_key)
            if const_val is None and rc == 3:
                # Fallback if BYD vs INS mismatch
                const_val = const_map.get("BYD") or const_map.get("INS")

            rating = int(diff_obj.get("rating", 0) or 0)
            rating_plus = bool(diff_obj.get("ratingPlus", False))
            if const_val is None:
                # Approximate fallback only if unmapped
                const_val = float(rating) + (0.7 if rating_plus else 0.0)

            notes = notes_map.get(diff_key)
            if notes is None and rc == 3:
                notes = notes_map.get("BYD") or notes_map.get("INS")

            diff_title_loc = diff_obj.get("title_localized")
            title_override = None
            titles_override = []
            if isinstance(diff_title_loc, dict) and diff_title_loc:
                title_override = diff_title_loc.get("en") or next(iter(diff_title_loc.values()), None)
                titles_override = collect_unique_strings(diff_title_loc)

            artist_override = diff_obj.get("artist")
            if isinstance(artist_override, str):
                artist_override = artist_override.strip() or None

            charts_out.append({
                "ratingClass": rc,
                "diff": diff_key,
                "rating": rating,
                "ratingPlus": rating_plus,
                "constant": float(const_val),
                "notes": int(notes) if notes is not None else None,
                "titleOverride": title_override,
                "titlesOverride": titles_override,
                "artistOverride": artist_override,
                "jacketOverride": bool(diff_obj.get("jacketOverride", False)),
            })
            chart_lookup[(song_id, rc)] = float(const_val)

        songs_out.append({
            "id": song_id,
            "idx": int(idx),
            "title": base_title,
            "titles": titles,
            "artist": artist,
            "searchTitles": search_titles,
            "searchArtists": search_artists,
            "set": song.get("set", ""),
            "charts": charts_out,
        })

    output = {
        "version": constants_data.get("version", ""),
        "updatedAt": constants_data.get("updatedAt", ""),
        "songs": songs_out,
    }

    root_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    out_path = os.path.join(root_dir, "app", "src", "main", "assets", "arc_charts.json")
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(output, f, ensure_ascii=False, separators=(",", ":"))

    print(f"Wrote {len(songs_out)} songs to {out_path} ({os.path.getsize(out_path)} bytes), version={output['version']}")

    st3_path = os.path.join(root_dir, "st3")
    if os.path.exists(st3_path):
        conn = sqlite3.connect(st3_path)
        rows = conn.execute("SELECT songId, songDifficulty FROM scores").fetchall()
        missing = [r for r in rows if (r[0], r[1]) not in chart_lookup]
        print(f"Verified st3 ({len(rows)} rows): missing charts = {len(missing)} {missing[:5]}")


if __name__ == "__main__":
    main()
