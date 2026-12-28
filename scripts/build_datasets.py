#!/usr/bin/env python3
"""
Builds compact, normalized Taiwan phone directory JSON datasets from official
government open-data portals & verified public directories for RingCheck.

Outputs under data/:
  - telemarketing-cs.json (NCCC bank lines + curated verified Taiwan bank/telecom/e-commerce/delivery CS & telemarketing)
  - banks.json            (FSC Financial Institutions, data.gov.tw dataset 6041)
  - gov-public.json       (Taiwan Post 5950 + MOI Police 6247 + Fire/Rescue 5969)
  - schools.json          (MOE Universities, Senior High, Junior High, Elementary Schools)
  - merchants.json        (Tourism Admin Restaurants 7779 + Hotels & B&Bs 7780)
  - medical.json          (NHI Contracted Medical Institutions 168341)
  - manifest.json         (Record counts and last-updated UTC timestamp)

Note: data/community-spam.json is community-curated (also auto-updated by community-report.yml)
      and never overwritten by this script.
"""

from __future__ import annotations

import csv
import datetime as dt
import html
import io
import json
import pathlib
import re
import sys
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
DATA_DIR = ROOT / "data"
DATA_DIR.mkdir(parents=True, exist_ok=True)

HEADERS = {"User-Agent": "RingCheck-OpenData-Sync/1.2 (+https://github.com/doctorwho132/RingCheck)"}


def fetch_bytes(url: str, timeout: int = 35) -> bytes:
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
    if not raw_phone:
        return []

    text = raw_phone.strip()
    trans = str.maketrans("０１２３４５６７８９（）－—、；，＃", "0123456789()--,;,#")
    text = text.translate(trans)
    text = re.sub(r"(?:#|轉|分機|ext\.?)\s*\d+.*", "", text, flags=re.IGNORECASE)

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
                for ac_len in (4, 3, 2):
                    prefix = digits[:ac_len]
                    if prefix in ("0836", "037", "049", "082", "089", "02", "03", "04", "05", "06", "07", "08"):
                        last_area = prefix
                        break

        if digits.startswith("0") and 8 <= len(digits) <= 10:
            if digits not in results:
                results.append(digits)
        elif len(digits) in (3, 4, 5) and digits in ("110", "113", "119", "165", "1911", "1922", "1955", "1966", "1988", "1999"):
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


def build_telemarketing_cs() -> list[dict]:
    """
    Combines live NCCC Taiwan bank authorization hotlines with a curated, verified directory
    of major Taiwan bank credit-card/loan CS, insurance, telecom, e-commerce, courier,
    utility, and airline official customer service & outbound lines.
    """
    entries: dict[str, dict] = {}

    curated = [
        # --- Major Taiwan Banks (Customer Service, Credit Card & Loan Center) ---
        ("0227458080", "中國信託銀行客服中心", "BANK", "SAFE", "官方 24 小時客服（亦常用於核卡／帳務照會；切勿依來電操作 ATM）"),
        ("0800024365", "中國信託免付費客服", "BANK", "SAFE", "中國信託銀行官方客服專線"),
        ("0227695000", "中國信託銀行外撥服務／行銷中心", "TELEMARKETING", "MEDIUM", "中國信託常見核卡、信貸或保單電話行銷外撥專線"),
        ("0223831000", "國泰世華銀行客服中心", "BANK", "SAFE", "官方 24 小時客服與信用卡服務專線"),
        ("0800818001", "國泰世華銀行免付費客服", "BANK", "SAFE", "國泰世華銀行官方客服"),
        ("0227551399", "國泰人壽客服專線", "BANK", "SAFE", "國泰人壽官方客服"),
        ("0800036599", "國泰人壽免付費專線", "BANK", "SAFE", "國泰人壽官方免付費客服"),
        ("0221821313", "玉山銀行客服中心", "BANK", "SAFE", "官方 24 小時信用卡與銀行客服"),
        ("0800301313", "玉山銀行免付費客服", "BANK", "SAFE", "玉山銀行官方免付費專線"),
        ("0221821988", "玉山銀行客服／照會專線", "BANK", "SAFE", "玉山銀行官方客服與申辦照會專線"),
        ("0226553355", "台新銀行客服中心", "BANK", "SAFE", "官方信用卡與銀行客服專線"),
        ("0800023123", "台新銀行免付費客服", "BANK", "SAFE", "台新銀行官方免付費專線"),
        ("0287989999", "台新 Richart 客服專線", "BANK", "SAFE", "台新數位銀行 Richart 官方客服"),
        ("0287516665", "台北富邦銀行客服中心", "BANK", "SAFE", "官方信用卡與個人金融客服"),
        ("0800099799", "台北富邦銀行免付費專線", "BANK", "SAFE", "台北富邦官方免付費客服"),
        ("0809000550", "富邦人壽客服專線", "BANK", "SAFE", "富邦人壽官方客服"),
        ("0800009888", "富邦產險客服專線", "BANK", "SAFE", "富邦產物保險官方客服"),
        ("0225287776", "永豐銀行信用卡客服", "BANK", "SAFE", "永豐銀行 24 小時信用卡客服專線"),
        ("0225059999", "永豐銀行銀行客服", "BANK", "SAFE", "永豐銀行官方客戶服務專線"),
        ("0800058888", "永豐銀行免付費專線", "BANK", "SAFE", "永豐銀行官方免付費客服"),
        ("0266129889", "星展銀行（台灣）客服中心", "BANK", "SAFE", "星展銀行官方信用卡與消金客服"),
        ("0800808889", "星展銀行免付費專線", "BANK", "SAFE", "星展銀行官方免付費客服"),
        ("0266166000", "匯豐銀行（台灣）客服中心", "BANK", "SAFE", "HSBC 匯豐銀行官方客服專線"),
        ("0800066365", "匯豐銀行免付費專線", "BANK", "SAFE", "HSBC 官方免付費客服"),
        ("0240580088", "渣打國際商業銀行客服", "BANK", "SAFE", "渣打銀行 24 小時客服專線"),
        ("0800051234", "渣打銀行免付費專線", "BANK", "SAFE", "渣打銀行官方免付費專線"),
        ("0221821968", "元大銀行客服中心", "BANK", "SAFE", "元大銀行官方客服與電銷停用窗口"),
        ("0800688168", "元大銀行免付費客服", "BANK", "SAFE", "元大銀行官方免付費專線"),
        ("0280239088", "凱基銀行客服中心", "BANK", "SAFE", "凱基銀行官方 24 小時客服"),
        ("0800255777", "凱基銀行免付費客服", "BANK", "SAFE", "凱基銀行官方免付費專線"),
        ("0280731166", "遠東商銀客服中心", "BANK", "SAFE", "遠東國際商業銀行官方客服"),
        ("0800261732", "遠東商銀免付費專線", "BANK", "SAFE", "遠東商銀官方免付費專線"),
        ("0225455168", "聯邦銀行信用卡客服", "BANK", "SAFE", "聯邦銀行 24 小時信用卡服務專線"),
        ("0225451788", "聯邦銀行客服專線", "BANK", "SAFE", "聯邦銀行官方客戶服務"),
        ("0225523111", "上海商銀客服中心", "BANK", "SAFE", "上海商業儲蓄銀行官方客服"),
        ("0800003111", "上海商銀免付費客服", "BANK", "SAFE", "上海商銀官方免付費專線"),
        ("0221811111", "第一銀行客服中心", "BANK", "SAFE", "第一商業銀行 24 小時客服"),
        ("0800031111", "第一銀行免付費客服", "BANK", "SAFE", "第一銀行官方免付費專線"),
        ("0221810101", "華南銀行客服中心", "BANK", "SAFE", "華南商業銀行官方客服"),
        ("0800487888", "華南銀行免付費客服", "BANK", "SAFE", "華南銀行官方免付費專線"),
        ("0221732999", "兆豐銀行客服中心", "BANK", "SAFE", "兆豐國際商業銀行 24 小時客服"),
        ("0800016168", "兆豐銀行免付費客服", "BANK", "SAFE", "兆豐銀行官方免付費專線"),
        ("0227222002", "合作金庫客服中心", "BANK", "SAFE", "合作金庫商業銀行客服"),
        ("0800033175", "合作金庫免付費客服", "BANK", "SAFE", "合庫官方免付費專線"),
        ("0223146633", "臺灣土地銀行客服", "BANK", "SAFE", "土地銀行 24 小時客服專線"),
        ("0800089369", "臺灣土地銀行免付費客服", "BANK", "SAFE", "土銀官方免付費專線"),
        ("0221910025", "臺灣銀行客服中心", "BANK", "SAFE", "臺灣銀行 24 小時客戶服務專線"),
        ("0800025168", "臺灣銀行免付費客服", "BANK", "SAFE", "臺灣銀行官方免付費專線（防冒用勿直接回撥）"),
        ("024122222", "彰化銀行客服中心", "BANK", "SAFE", "彰化商業銀行官方客服"),
        ("0800365889", "彰化銀行免付費客服", "BANK", "SAFE", "彰銀官方免付費專線"),
        ("0223577171", "臺灣企銀客服中心", "BANK", "SAFE", "臺灣中小企業銀行官方客服"),
        ("0800017171", "臺灣企銀免付費客服", "BANK", "SAFE", "臺企銀官方免付費專線"),
        ("0221711055", "新光銀行客服中心", "BANK", "SAFE", "新光商業銀行官方客服"),
        ("0800081108", "新光銀行免付費專線", "BANK", "SAFE", "新光銀行官方免付費客服"),
        ("0800031115", "新光人壽客服專線", "BANK", "SAFE", "新光人壽官方免費客服"),
        ("0800020060", "南山人壽客服專線", "BANK", "SAFE", "南山人壽 24 小時官方客服"),
        ("0800098889", "台灣人壽客服專線", "BANK", "SAFE", "台灣人壽官方免付費專線"),
        ("0800011686", "安聯人壽客服專線", "BANK", "SAFE", "安聯人壽官方免付費客服"),
        ("0800011709", "保誠人壽客服專線", "BANK", "SAFE", "保誠人壽官方免付費客服"),
        ("0800011099", "全球人壽客服專線", "BANK", "SAFE", "全球人壽官方免付費客服"),
        ("0800008850", "安達人壽客服／電銷中心", "TELEMARKETING", "MEDIUM", "安達人壽（原康健人壽）官方客服與常見保險電銷機構"),
        ("0800011709", "保誠人壽客服中心", "BANK", "SAFE", "保誠人壽官方客服"),
        ("0277001999", "LINE Bank 連線銀行客服", "BANK", "SAFE", "LINE Bank 純網銀官方客服"),
        ("0277551888", "將來銀行 NEXT BANK 客服", "BANK", "SAFE", "將來銀行純網銀官方客服"),
        ("0277500000", "樂天國際銀行客服", "BANK", "SAFE", "樂天純網銀官方客服"),
        ("0227191919", "聯合信用卡處理中心（NCCC）", "BANK", "SAFE", "NCCC 信用卡授權與特約商店客服"),

        # --- Telecoms (Official Customer Service & Outbound Retention/Sales) ---
        ("0800080123", "中華電信免付費客服專線", "BUSINESS", "SAFE", "中華電信 24 小時官方客服（帶 +886 則為詐騙冒用）"),
        ("0800080090", "中華電信行動電話客服", "BUSINESS", "SAFE", "中華電信行動業務官方客服"),
        ("0800080412", "中華電信固網寬頻客服", "BUSINESS", "SAFE", "HiNet／光世代寬頻官方障礙與客服專線"),
        ("0809000852", "台灣大哥大客服專線", "BUSINESS", "SAFE", "台灣大哥大官方免費客服"),
        ("0266062999", "台灣大哥大客服／外撥中心", "TELEMARKETING", "MEDIUM", "台灣大哥大常見續約方案推銷與客服外撥專線"),
        ("0800058885", "遠傳電信免付費客服", "BUSINESS", "SAFE", "遠傳電信官方客戶服務專線"),
        ("024495888", "遠傳電信客服專線", "BUSINESS", "SAFE", "遠傳電信行動與寬頻客服"),
        ("0277003999", "凱擘大寬頻／台灣大寬頻客服", "BUSINESS", "SAFE", "有線電視與寬頻官方客服"),
        ("0809006899", "中嘉寬頻客服專線", "BUSINESS", "SAFE", "有線電視與光纖寬頻客服"),

        # --- E-Commerce, Retail & Payment Platforms ---
        ("0266366559", "momo 購物網客服專線", "BUSINESS", "SAFE", "網購官方客服（若要求解除分期或操作 ATM 必為詐騙）"),
        ("0285127148", "momo 購物網外撥聯絡電話", "BUSINESS", "SAFE", "momo 訂單確認與售後聯絡（切勿依來電操作網銀）"),
        ("0227000898", "PChome 24h 購物客服", "BUSINESS", "SAFE", "網購官方客服（切勿依來電操作 ATM）"),
        ("0266366559", "momo 購物網客服", "BUSINESS", "SAFE", "網購官方客服"),
        ("0266315099", "蝦皮購物客服專線", "BUSINESS", "SAFE", "電商官方客服（切勿提供簡訊驗證碼）"),
        ("0226535588", "博客來網路書店客服", "BUSINESS", "SAFE", "網路書店官方客服（防範解除分期詐騙）"),
        ("0277229966", "Yahoo 奇摩購物客服", "BUSINESS", "SAFE", "電商官方客服"),
        ("0800010001", "7-ELEVEN 統一超商客服", "BUSINESS", "SAFE", "超商官方免付費客服"),
        ("0800221363", "全家便利商店客服", "BUSINESS", "SAFE", "超商官方免付費客服"),
        ("0800010178", "全聯福利中心客服", "BUSINESS", "SAFE", "全聯官方免付費客服"),
        ("0809000166", "Costco 好市多台灣客服", "BUSINESS", "SAFE", "好市多會員服務專線"),
        ("024128869", "IKEA 宜家家居台灣客服", "BUSINESS", "SAFE", "IKEA 官方客服專線"),
        ("0221921023", "街口支付客服中心", "BUSINESS", "SAFE", "電子支付官方客服"),
        ("0266315166", "LINE Pay 台灣客服專線", "BUSINESS", "SAFE", "LINE Pay 官方客服"),
        ("0287526388", "悠遊卡公司客服中心", "BUSINESS", "SAFE", "悠遊卡／悠遊付官方客服"),

        # --- Couriers, Logistics & Delivery ---
        ("024128888", "黑貓宅急便客服中心", "DELIVERY", "SAFE", "統一速達宅配物流客服"),
        ("024128866", "新竹物流客服中心", "DELIVERY", "SAFE", "宅配貨運官方客服"),
        ("0266181818", "嘉里大榮物流客服", "DELIVERY", "SAFE", "貨運物流官方客服"),
        ("0266182828", "台灣宅配通（大嘴鳥）客服", "DELIVERY", "SAFE", "宅配物流官方客服"),
        ("0800088830", "順豐速運台灣客服", "DELIVERY", "SAFE", "國際與國內快遞客服"),
        ("0800769888", "DHL 台灣客服專線", "DELIVERY", "SAFE", "國際快遞官方客服"),
        ("0800075075", "FedEx 台灣客服專線", "DELIVERY", "SAFE", "國際快遞官方客服"),
        ("0800365868", "UPS 台灣客服專線", "DELIVERY", "SAFE", "國際快遞官方客服"),
        ("0277414633", "foodpanda 客服／合作窗口", "DELIVERY", "SAFE", "外送平台聯絡電話"),

        # --- Transport, Utilities & Public Services ---
        ("0800010010", "台灣高鐵客服專線", "BUSINESS", "SAFE", "高鐵免付費官方客服"),
        ("0240663000", "台灣高鐵 24 小時語音客服", "BUSINESS", "SAFE", "高鐵客服專線"),
        ("0800765888", "臺鐵公司 24 小時客服", "GOVERNMENT", "SAFE", "臺鐵免付費服務專線"),
        ("0221910096", "臺鐵公司客服專線", "GOVERNMENT", "SAFE", "臺鐵客戶服務中心"),
        ("0221812345", "台北捷運 24 小時客服", "GOVERNMENT", "SAFE", "北捷官方服務專線"),
        ("0800031212", "台灣電力公司 1911 專線", "GOVERNMENT", "SAFE", "台電官方服務專線"),
        ("0800000876", "台灣自來水公司客服", "GOVERNMENT", "SAFE", "自來水官方服務專線"),
        ("0800030598", "衛福部健保署諮詢專線", "GOVERNMENT", "SAFE", "全民健康保險免付費諮詢專線"),
        ("0800000321", "財政部國稅局免費專線", "GOVERNMENT", "SAFE", "國稅局稅務諮詢專線"),
        ("0800080117", "台灣中油客服專線", "GOVERNMENT", "SAFE", "中油 1912 服務專線"),
        ("024129000", "中華航空台灣客服", "BUSINESS", "SAFE", "華航訂位與客服中心"),
        ("0225011999", "長榮航空台灣客服", "BUSINESS", "SAFE", "長榮航空訂位與客服中心"),
        ("0227911199", "星宇航空客服中心", "BUSINESS", "SAFE", "星宇航空官方客服"),
        ("0277531088", "台灣虎航客服中心", "BUSINESS", "SAFE", "台灣虎航官方客服"),

        # --- Well-known Taiwan Tech / Hardware Support ---
        ("0800020021", "Apple 台灣官方技術支援", "BUSINESS", "SAFE", "蘋果台灣免付費客服"),
        ("0800329999", "Samsung 台灣三星客服", "BUSINESS", "SAFE", "三星官方免付費客服"),
        ("0800093456", "ASUS 華碩台灣客服", "BUSINESS", "SAFE", "華碩官方技術支援專線"),
        ("0800258222", "Acer 宏碁台灣客服", "BUSINESS", "SAFE", "宏碁官方客服專線"),
        ("0800018880", "MSI 微星台灣客服", "BUSINESS", "SAFE", "微星官方客服專線"),
        ("0226599900", "Sony 台灣索尼客服", "BUSINESS", "SAFE", "Sony 官方客服中心"),
    ]

    for phone_raw, label, cat, risk, note in curated:
        for phone in extract_taiwan_phones(phone_raw):
            entries[phone] = make_compact_entry(phone, label, cat, risk, note)

    # Dynamically merge live NCCC Taiwan Bank Authorization Hotlines
    try:
        raw = fetch_bytes("https://www.nccc.com.tw/wps/wcm/connect/zh/home/AuthorizedStoreArea/CustomerService/BankLine", timeout=25)
        page = raw.decode("utf-8", errors="replace")
        rows = re.findall(r"<tr[^>]*>(.*?)</tr>", page, flags=re.S | re.I)
        for r in rows:
            cells = [
                html.unescape(re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", c))).strip()
                for c in re.findall(r"<t[dh][^>]*>(.*?)</t[dh]>", r, flags=re.S | re.I)
            ]
            if len(cells) < 2:
                continue
            bank_name = cells[0].replace("\u00a0", "").strip()
            if not bank_name or bank_name in ("銀行名稱", "發卡機構"):
                continue
            for cell in cells[1:]:
                cleaned = cell.replace("\u00a0", "").strip()
                for phone in extract_taiwan_phones(cleaned):
                    if phone not in entries:
                        entries[phone] = make_compact_entry(
                            phone=phone,
                            label=f"{bank_name} 信用卡授權／客服專線",
                            category="BANK",
                            risk="SAFE",
                            note="聯合信用卡處理中心（NCCC）公開銀行專線",
                        )
    except Exception as e:
        print(f"[telemarketing-cs] NCCC scrape warning: {e}", file=sys.stderr)

    return list(entries.values())


def build_banks() -> list[dict]:
    urls = []
    try:
        urls = discover_dataset_urls(6041, ("CSV",))
    except Exception as e:
        print(f"[banks] metadata lookup warning: {e}", file=sys.stderr)
    if not urls:
        urls = ["https://stat.fsc.gov.tw/api/v1/public/datasets/6041/export"]

    raw = fetch_bytes(urls[0], timeout=35)
    text = decode_taiwan_text(raw)
    reader = csv.DictReader(io.StringIO(text))

    entries: dict[str, dict] = {}
    for row in reader:
        name = (row.get("機構名稱") or "").strip()
        phone_raw = (row.get("電話") or "").strip()
        addr = (row.get("地址") or "").strip()
        if not name or not phone_raw:
            continue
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
        raw = fetch_bytes(post_urls[0], timeout=35)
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
            raw = fetch_bytes(u, timeout=35)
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
            raw = fetch_bytes(u, timeout=35)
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


def build_schools() -> list[dict]:
    """
    Fetches official Taiwan MOE school directories across all levels:
      - Universities / Colleges (u1_new.csv)
      - Senior High / Vocational Schools (high.csv)
      - Junior High Schools (j1_new.csv)
      - Elementary Schools (e1_new.csv)
    """
    entries: dict[str, dict] = {}
    school_specs = [
        ("大專校院", ("115", "114", "113"), ("u1_new.csv",)),
        ("高級中等學校", ("115", "114", "113"), ("high.csv", "high_new.csv")),
        ("國民中學", ("115", "114", "113"), ("j1_new.csv",)),
        ("國民小學", ("115", "114", "113"), ("e1_new.csv",)),
    ]

    for level_label, years, filenames in school_specs:
        fetched_text = None
        for year in years:
            for fname in filenames:
                url = f"https://stats.moe.gov.tw/files/school/{year}/{fname}"
                try:
                    raw = fetch_bytes(url, timeout=25)
                    fetched_text = decode_taiwan_text(raw)
                    break
                except Exception:
                    continue
            if fetched_text:
                break

        if not fetched_text:
            print(f"[schools] Could not fetch {level_label}", file=sys.stderr)
            continue

        # MOE CSVs have 1-2 title lines before the actual header row containing '學校名稱'
        lines = fetched_text.splitlines()
        header_idx = None
        for idx, line in enumerate(lines[:10]):
            if "學校名稱" in line and "電話" in line:
                header_idx = idx
                break
        if header_idx is None:
            # Fallback: inspect positional columns (code, name, public/private, city, addr, phone)
            reader = csv.reader(io.StringIO(fetched_text))
            for row in reader:
                if len(row) < 6:
                    continue
                # Find first cell that looks like a Taiwan phone number "(02)..." or "02-..."
                name_candidates = [c.strip() for c in row[:4] if any(w in c for w in ("大學", "學院", "高中", "高職", "高工", "高商", "國中", "國小", "學校", "專校", "中學"))]
                phone_candidates = [c.strip() for c in row if re.search(r"\(0\d{1,3}\)\d{6,8}|0\d{1,3}-\d{6,8}", c)]
                if not name_candidates or not phone_candidates:
                    continue
                school_name = name_candidates[0]
                for phone in extract_taiwan_phones(phone_candidates[0]):
                    if phone not in entries:
                        entries[phone] = make_compact_entry(
                            phone=phone,
                            label=school_name,
                            category="SCHOOL",
                            risk="SAFE",
                            note=f"教育部登記{level_label}",
                        )
            continue

        dict_reader = csv.DictReader(io.StringIO("\n".join(lines[header_idx:])))
        for row in dict_reader:
            name = (row.get("學校名稱") or "").strip()
            phone_raw = (row.get("電話") or "").strip()
            addr = (row.get("地址") or "").strip()
            pub_priv = (row.get("公/私立") or "").strip()
            if not name or not phone_raw:
                continue
            addr_clean = re.sub(r"^\[\d+\]", "", addr).strip()
            note_parts = [p for p in (f"教育部{level_label}", pub_priv, addr_clean) if p]
            for phone in extract_taiwan_phones(phone_raw):
                if phone not in entries:
                    entries[phone] = make_compact_entry(
                        phone=phone,
                        label=name,
                        category="SCHOOL",
                        risk="SAFE",
                        note="｜".join(note_parts),
                    )

    return list(entries.values())


def build_merchants() -> list[dict]:
    """
    Fetches Taiwan Tourism Administration open-data Restaurants (dataset 7779)
    and Hotels/B&Bs (dataset 7780) JSON ZIP archives.
    """
    entries: dict[str, dict] = {}
    sources = [
        ("餐飲", "https://media.taiwan.net.tw/XMLReleaseAll_public/v2.0/Zh_tw/Restaurant-json.zip", "Restaurants", "RestaurantName"),
        ("旅宿", "https://media.taiwan.net.tw/XMLReleaseAll_public/v2.0/Zh_tw/Hotel-json.zip", "Hotels", "HotelName"),
    ]

    for tag, url, list_key, name_key in sources:
        try:
            raw = fetch_bytes(url, timeout=45)
            zf = zipfile.ZipFile(io.BytesIO(raw))
            json_files = [n for n in zf.namelist() if n.endswith("List.json") and "Service" not in n]
            if not json_files:
                continue
            data = json.loads(zf.read(json_files[0]).decode("utf-8-sig"))
            items = data.get(list_key, [])
            for item in items:
                name = (item.get(name_key) or "").strip()
                if not name:
                    continue
                addr_obj = item.get("PostalAddress") or {}
                city = (addr_obj.get("City") or "").strip()
                town = (addr_obj.get("Town") or "").strip()
                street = (addr_obj.get("StreetAddress") or "").strip()
                addr = f"{city}{town}{street}".strip()

                tels = item.get("Telephones") or []
                for tel_obj in tels:
                    raw_tel = (tel_obj.get("Tel") or "") if isinstance(tel_obj, dict) else str(tel_obj)
                    for phone in extract_taiwan_phones(raw_tel):
                        if phone not in entries:
                            entries[phone] = make_compact_entry(
                                phone=phone,
                                label=name,
                                category="BUSINESS",
                                risk="SAFE",
                                note=f"觀光署登記{tag}｜{addr}" if addr else f"觀光署登記{tag}",
                            )
        except Exception as e:
            print(f"[merchants] {tag} error: {e}", file=sys.stderr)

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
    serialized = json.dumps(entries, ensure_ascii=False, separators=(",", ":"))
    path.write_text(serialized, encoding="utf-8")
    print(f"[ok] Wrote {filename}: {len(entries)} entries ({len(serialized):,} bytes)")
    return len(entries)


def main() -> int:
    counts = {}

    for filename, builder in (
        ("telemarketing-cs.json", build_telemarketing_cs),
        ("banks.json", build_banks),
        ("gov-public.json", build_gov_public),
        ("schools.json", build_schools),
        ("merchants.json", build_merchants),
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
        "totalEntries": sum(counts.values()),
    }
    (DATA_DIR / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print("Manifest:", json.dumps(manifest, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
