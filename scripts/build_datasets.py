#!/usr/bin/env python3
"""
Builds compact, normalized Taiwan phone directory JSON datasets from official
government open-data portals for RingCheck.

Outputs under data/:
  - banks.json       (FSC Financial Institutions, data.gov.tw dataset 6041)
  - gov-public.json  (Taiwan Post dataset 5950 + MOI Police 6247 + Fire/Rescue 5969)
  - medical.json     (NHI Contracted Medical Institutions, dataset 168341)
  - manifest.json    (Record counts and last-updated UTC timestamp)

Note: data/community-spam.json is community-curated and never overwritten by this script.
"""

from __future__ import annotations

import csv
import datetime as dt
import io
import json
import pathlib
import re
import sys
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
DATA_DIR = ROOT / "data"
DATA_DIR.mkdir(parents=True, exist_ok=True)

HEADERS = {"User-Agent": "RingCheck-OpenData-Sync/1.1 (+https://github.com/doctorwho132/RingCheck)"}


def fetch_bytes(url: str, timeout: int = 30) -> bytes:
    req = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read()


def decode_taiwan_text(raw: bytes) -> str:
    for enc in ("utf-8-sig", "utf-8", "cp950", "big5"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", errors="replace")


def discover_dataset_urls(dataset_id: int, preferred_formats=("CSV",)) -> list[str]:
    meta_url = f"https://data.gov.tw/api/v2/rest/dataset/{dataset_id}"
    raw = fetch_bytes(meta_url, timeout=20)
    data = json.loads(raw.decode("utf-8"))
    dists = data.get("result", {}).get("distribution", [])
    urls = []
    for d in dists:
        fmt = (d.get("resourceFormat") or "").upper()
        u = (d.get("resourceDownloadUrl") or "").strip()
        if u and (not preferred_formats or fmt in preferred_formats):
            urls.append(u)
    return urls


def extract_taiwan_phones(raw_phone: str, area_code: str = "") -> list[str]:
    """
    Extracts one or more normalized Taiwan phone numbers from messy government strings
    such as '(02)2349-3456#100', '02-23456789、23456780', '039365027', etc.
    """
    if not raw_phone:
        return []

    text = raw_phone.strip()
    # Convert full-width digits/symbols to half-width
    trans = str.maketrans("０１２３４５６７８９（）－—、；，＃", "0123456789()--,;,#")
    text = text.translate(trans)

    # Strip trailing extensions like #123, 轉123, 分機123, ext 123
    text = re.sub(r"(?:#|轉|分機|ext\.?)\s*\d+.*", "", text, flags=re.IGNORECASE)

    # Split multiple candidate numbers
    parts = re.split(r"[/,;|\n]+", text)
    results: list[str] = []

    area_digits = re.sub(r"\D", "", area_code.translate(trans)) if area_code else ""
    if area_digits and not area_digits.startswith("0") and len(area_digits) <= 3:
        area_digits = "0" + area_digits

    last_area = area_digits

    for part in parts:
        p = part.strip()
        if not p:
            continue
        # Capture area code in parentheses like (02)23493456
        m = re.match(r"^\(?(\d{2,4})\)?[\s\-]*(.+)$", p)
        if m and p.startswith("("):
            ac = m.group(1)
            if not ac.startswith("0"):
                ac = "0" + ac
            last_area = ac
            digits = ac + re.sub(r"\D", "", m.group(2))
        else:
            digits = re.sub(r"\D", "", p)
            if not digits:
                continue
            if digits.startswith("886") and len(digits) >= 10:
                rest = digits[3:]
                digits = rest if rest.startswith("0") else "0" + rest
            elif not digits.startswith("0"):
                if last_area:
                    digits = last_area + digits
                elif len(digits) == 9 and digits.startswith("9"):
                    digits = "0" + digits
            else:
                # Remember inferred area code for subsequent parts in same cell
                for ac_len in (4, 3, 2):
                    prefix = digits[:ac_len]
                    if prefix in ("0836", "037", "049", "082", "089", "02", "03", "04", "05", "06", "07", "08"):
                        last_area = prefix
                        break

        # Validate realistic Taiwan phone length (7-10 digits starting with 0, or 3-5 short codes)
        if digits.startswith("0") and 8 <= len(digits) <= 10:
            if digits not in results:
                results.append(digits)
        elif len(digits) in (3, 4, 5) and digits in ("110", "119", "165", "1922", "1955", "1966", "1988", "1999"):
            if digits not in results:
                results.append(digits)

    return results


def make_compact_entry(phone: str, label: str, category: str, risk: str = "SAFE", note: str = "") -> dict:
    entry = {
        "p": phone,
        "l": label.strip()[:80],
        "c": category,
        "r": risk,
    }
    clean_note = note.strip()[:120]
    if clean_note:
        entry["n"] = clean_note
    return entry


def build_banks() -> list[dict]:
    urls = []
    try:
        urls = discover_dataset_urls(6041, ("CSV",))
    except Exception as e:
        print(f"[banks] metadata lookup warning: {e}", file=sys.stderr)
    if not urls:
        urls = ["https://stat.fsc.gov.tw/api/v1/public/datasets/6041/export"]

    raw = fetch_bytes(urls[0], timeout=30)
    text = decode_taiwan_text(raw)
    reader = csv.DictReader(io.StringIO(text))

    entries: dict[str, dict] = {}
    for row in reader:
        name = (row.get("機構名稱") or "").strip()
        phone_raw = (row.get("電話") or "").strip()
        addr = (row.get("地址") or "").strip()
        if not name or not phone_raw:
            continue
        # Clean overly verbose legal suffixes for clearer caller-ID overlay display
        short_name = name.replace("股份有限公司", "").strip() or name
        for phone in extract_taiwan_phones(phone_raw):
            if phone not in entries:
                entries[phone] = make_compact_entry(
                    phone=phone,
                    label=short_name,
                    category="BANK",
                    risk="SAFE",
                    note=f"金管會登記金融機構｜{addr}" if addr else "金管會登記金融機構",
                )
    return list(entries.values())


def build_gov_public() -> list[dict]:
    entries: dict[str, dict] = {}

    # 1. Taiwan Post branches (dataset 5950)
    try:
        post_urls = discover_dataset_urls(5950, ("CSV",))
        if not post_urls:
            post_urls = [
                "https://www.post.gov.tw/post/internet/Templates/getOpenDataFile.jsp?vkey=B484EB27-B3F0-4D02-8F62-047D20C64078"
            ]
        raw = fetch_bytes(post_urls[0], timeout=30)
        text = decode_taiwan_text(raw)
        reader = csv.DictReader(io.StringIO(text))
        for row in reader:
            branch = (row.get("局名") or row.get("電腦局名") or "").strip()
            addr = (row.get("地址") or "").strip()
            city = (row.get("縣市") or "").strip()
            if not branch:
                continue
            label = branch if "郵局" in branch else f"中華郵政 {branch}"
            for field, suffix in (("郵務電話", "郵務"), ("儲匯電話", "儲匯")):
                for phone in extract_taiwan_phones(row.get(field) or ""):
                    if phone not in entries:
                        entries[phone] = make_compact_entry(
                            phone=phone,
                            label=f"{label}（{suffix}）",
                            category="GOVERNMENT",
                            risk="SAFE",
                            note=f"中華郵政營業據點｜{city}{addr}",
                        )
    except Exception as e:
        print(f"[gov-public] Taiwan Post error: {e}", file=sys.stderr)

    # 2. MOI Police Precinct Contact Numbers (dataset 6247)
    try:
        police_urls = discover_dataset_urls(6247, ("CSV",))
        for u in police_urls[:1]:
            raw = fetch_bytes(u, timeout=30)
            text = decode_taiwan_text(raw)
            reader = csv.DictReader(io.StringIO(text))
            for row in reader:
                dept = (row.get("DeptNm") or row.get("管轄警察局") or "").strip()
                branch = (row.get("BranchNm") or row.get("分局") or "").strip()
                contact = (row.get("Contact") or row.get("聯繫窗口") or "").strip()
                phone_raw = (row.get("ContactNumber") or row.get("聯繫電話") or "").strip()
                if dept in ("管轄警察局", "") and branch in ("分局", ""):
                    continue
                label_parts = [p for p in (dept, branch, contact) if p and p not in ("無",)]
                label = " ".join(dict.fromkeys(label_parts))
                if not label or not phone_raw:
                    continue
                for phone in extract_taiwan_phones(phone_raw):
                    if phone not in entries:
                        entries[phone] = make_compact_entry(
                            phone=phone,
                            label=label,
                            category="GOVERNMENT",
                            risk="SAFE",
                            note="內政部警政署公開聯繫窗口",
                        )
    except Exception as e:
        print(f"[gov-public] Police dataset 6247 error: {e}", file=sys.stderr)

    # 3. MOI Fire / Rescue / Emergency Response Centers (dataset 5969)
    try:
        rescue_urls = discover_dataset_urls(5969, ("CSV",))
        for u in rescue_urls:
            raw = fetch_bytes(u, timeout=30)
            text = decode_taiwan_text(raw)
            reader = csv.DictReader(io.StringIO(text))
            for row in reader:
                name = (
                    row.get("名稱")
                    or row.get("消防分隊名稱")
                    or row.get("單位名稱")
                    or row.get("機關名稱")
                    or ""
                ).strip()
                phone_raw = (row.get("聯絡電話") or row.get("電話") or "").strip()
                addr = (row.get("地址") or "").strip()
                if not name or not phone_raw:
                    continue
                for phone in extract_taiwan_phones(phone_raw):
                    if phone not in entries:
                        entries[phone] = make_compact_entry(
                            phone=phone,
                            label=name,
                            category="GOVERNMENT",
                            risk="SAFE",
                            note=f"消防與災害應變單位｜{addr}" if addr else "消防與災害應變單位",
                        )
    except Exception as e:
        print(f"[gov-public] Rescue dataset 5969 error: {e}", file=sys.stderr)

    return list(entries.values())


def build_medical() -> list[dict]:
    urls = []
    try:
        urls = discover_dataset_urls(168341, ("CSV",))
    except Exception as e:
        print(f"[medical] metadata lookup warning: {e}", file=sys.stderr)
    if not urls:
        urls = ["https://info.nhi.gov.tw/api/iode0000s01/Dataset?rId=A21030000I-D2100G-001"]

    raw = fetch_bytes(urls[0], timeout=45)
    text = decode_taiwan_text(raw)
    reader = csv.DictReader(io.StringIO(text))

    entries: dict[str, dict] = {}
    for row in reader:
        name = (row.get("醫事機構名稱") or "").strip()
        area = (row.get("電話區域號碼") or "").strip()
        num = (row.get("電話號碼") or "").strip()
        addr = (row.get("機構地址") or "").strip()
        ownership = (row.get("權屬別名稱") or "").strip()
        if not name or not num:
            continue
        for phone in extract_taiwan_phones(num, area_code=area):
            if phone not in entries:
                note_parts = [p for p in (ownership, addr) if p]
                entries[phone] = make_compact_entry(
                    phone=phone,
                    label=name,
                    category="MEDICAL",
                    risk="SAFE",
                    note="｜".join(note_parts),
                )
    return list(entries.values())


def save_dataset(filename: str, entries: list[dict]) -> int:
    path = DATA_DIR / filename
    if not entries:
        print(f"[warn] {filename} produced 0 entries; keeping existing file if present.", file=sys.stderr)
        if path.exists():
            return len(json.loads(path.read_text(encoding="utf-8")))
        return 0
    # Compact minified JSON to minimize mobile download size
    serialized = json.dumps(entries, ensure_ascii=False, separators=(",", ":"))
    path.write_text(serialized, encoding="utf-8")
    print(f"[ok] Wrote {filename}: {len(entries)} entries ({len(serialized):,} bytes)")
    return len(entries)


def main() -> int:
    counts = {}

    for filename, builder in (
        ("banks.json", build_banks),
        ("gov-public.json", build_gov_public),
        ("medical.json", build_medical),
    ):
        try:
            items = builder()
            counts[filename] = save_dataset(filename, items)
        except Exception as e:
            print(f"[error] Failed building {filename}: {e}", file=sys.stderr)
            existing = DATA_DIR / filename
            if existing.exists():
                counts[filename] = len(json.loads(existing.read_text(encoding="utf-8")))
            else:
                counts[filename] = 0

    community_path = DATA_DIR / "community-spam.json"
    if community_path.exists():
        counts["community-spam.json"] = len(json.loads(community_path.read_text(encoding="utf-8")))

    manifest = {
        "updatedAtUtc": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "datasets": counts,
    }
    (DATA_DIR / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print("Manifest:", json.dumps(manifest, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
