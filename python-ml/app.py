import io
import zipfile
import re
import difflib
import joblib
import requests
import pandas as pd
from urllib.parse import urljoin
from flask import Flask, request, jsonify

app = Flask(__name__)

bundle = joblib.load("url_model.pkl")
model = bundle["model"]
feature_cols = bundle["features"]

SUSPICIOUS_PATTERN = r"login|verify|update|secure|account|banking|otp|free|bonus|claim|urgent|suspended|pw|mykad"
IP_PATTERN = r"\b\d{1,3}(?:\.\d{1,3}){3}\b"
RISKY_TLDS = (".xyz", ".top", ".click", ".info", ".vip", ".loan", ".gq", ".tk", ".ml", ".cf")

OFFICIAL_MY_DOMAINS = [
    "maybank2u.com.my",
    "cimbclicks.com.my",
    "touchngo.com.my",
    "hasil.gov.my",
    "pbebank.com",
    "rhbgroup.com",
    "bankislam.biz",
    "ambank.com.my",
    "hongleongconnect.my",
    "bsn.com.my",
    "shopee.com.my",
    "lazada.com.my",
]

SHORTENER_DOMAINS = (
    "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd",
    "buff.ly", "rebrand.ly", "cutt.ly", "s.id", "shorturl.at", "rb.gy"
)

def unshorten_url(url: str, max_redirects: int = 5, timeout: int = 3):
    current_url = url.strip()
    if not current_url.lower().startswith(("http://", "https://")):
        current_url = "http://" + current_url

    host = re.sub(r"^https?://", "", current_url.lower()).split("/")[0].replace("www.", "")
    is_known_shortener = any(host == d or host.endswith("." + d) for d in SHORTENER_DOMAINS)

    if not is_known_shortener:
        return url, False, None

    last_resolved = current_url
    err_msg = None
    visited = set()

    for _ in range(max_redirects):
        if current_url in visited:
            break
        visited.add(current_url)
        try:
            resp = requests.head(
                current_url,
                allow_redirects=False,
                timeout=timeout,
                headers={"User-Agent": "AegisMY-URL-Scanner/1.0"}
            )
            if 300 <= resp.status_code < 400 and "Location" in resp.headers:
                next_url = urljoin(current_url, resp.headers["Location"])
                last_resolved = next_url
                current_url = next_url
            else:
                break
        except Exception as e:
            err_msg = str(e)
            break

    if last_resolved.strip().lower() != url.strip().lower():
        return last_resolved, True, None
    return url, False, (err_msg or "Tiada redirect ditemui")

def check_lookalike(hostname: str):
    host = hostname.split(":")[0].lower().strip()
    if host in OFFICIAL_MY_DOMAINS:
        return None, 0.0

    for official in OFFICIAL_MY_DOMAINS:
        if host.endswith("." + official):
            return None, 0.0

    best_match = None
    best_ratio = 0.0
    for official in OFFICIAL_MY_DOMAINS:
        ratio_full = difflib.SequenceMatcher(None, host, official).ratio()
        official_base = official.split(".")[0]
        host_base = host.split(".")[0]
        ratio_base = difflib.SequenceMatcher(None, host_base, official_base).ratio()
        score = max(ratio_full, ratio_base)
        if score > best_ratio:
            best_ratio = score
            best_match = official

    if best_ratio >= 0.75:
        return best_match, best_ratio
    return None, best_ratio

def extract_features(url: str):
    raw_lower = url.lower().strip()
    clean = re.sub(r"^https?://", "", raw_lower)
    clean = re.sub(r"^www\.", "", clean)
    hostname = clean.split("/")[0]

    keyword_hits = len(re.findall(SUSPICIOUS_PATTERN, clean))
    has_ip = 1 if re.search(IP_PATTERN, hostname) else 0
    has_at = 1 if "@" in clean else 0
    has_https = 1 if raw_lower.startswith("https://") else 0
    has_risky_tld = 1 if hostname.endswith(RISKY_TLDS) else 0

    lookalike_target, lookalike_ratio = check_lookalike(hostname)
    is_lookalike = 1 if lookalike_target else 0

    feats = {
        "url_length": len(clean),
        "num_dots": clean.count("."),
        "num_hyphens": clean.count("-"),
        "num_digits": sum(c.isdigit() for c in clean),
        "num_slashes": clean.count("/"),
        "has_at": has_at,
        "has_ip": has_ip,
        "keyword_hits": keyword_hits,
    }

    indicators = []
    if is_lookalike:
        pct = int(round(lookalike_ratio * 100))
        indicators.append(f"Amaran Lookalike ({pct}%): Hampir menyerupai domain rasmi '{lookalike_target}'")
    if not has_https:
        indicators.append("Tiada sambungan selamat (HTTPS)")
    if keyword_hits > 0:
        indicators.append(f"Mengandungi {keyword_hits} kata kunci mencurigakan")
    if has_ip:
        indicators.append("Menggunakan alamat IP secara langsung")
    if has_at:
        indicators.append("Mengandungi aksara '@' yang boleh mengelirukan")
    if has_risky_tld:
        indicators.append("Menggunakan domain TLD yang kerap disalahgunakan")
    # 5. Semak nama fail di dalam arkib ZIP (statik dalam memori, tanpa ekstrak/execute)
    if magic_type == "ZIP / APK / Office Document" or lower_name.endswith(".zip"):
        try:
            with zipfile.ZipFile(io.BytesIO(raw_bytes)) as zf:
                bad_inner = [
                    name for name in zf.namelist()
                    if name.lower().endswith(DANGEROUS_EXTENSIONS)
                ]
                if bad_inner:
                    score += 0.55
                    sample = ", ".join(bad_inner[:3])
                    indicators.append(f"Fail berisiko tinggi dikesan di dalam arkib ZIP: {sample}")
        except zipfile.BadZipFile:
            indicators.append("Struktur arkib ZIP rosak atau tidak sah")

    if not indicators:
        indicators.append("Tiada corak mencurigakan yang ketara")

    meta = {
        "has_https": has_https,
        "has_risky_tld": has_risky_tld,
        "has_ip": has_ip,
        "has_at": has_at,
        "keyword_hits": keyword_hits,
        "num_hyphens": feats["num_hyphens"],
        "is_lookalike": is_lookalike,
        "lookalike_target": lookalike_target,
    }
    return feats, indicators, meta

def compute_hybrid_score(ml_prob: float, meta: dict) -> float:
    heuristic = 0.0
    if meta["is_lookalike"]:
        heuristic += 0.55
    if not meta["has_https"]:
        heuristic += 0.25
    if meta["keyword_hits"] > 0:
        heuristic += min(0.45, meta["keyword_hits"] * 0.15)
    if meta["has_ip"]:
        heuristic += 0.40
    if meta["has_at"]:
        heuristic += 0.35
    if meta["has_risky_tld"]:
        heuristic += 0.20
    if meta["num_hyphens"] >= 2:
        heuristic += 0.10
    heuristic = min(1.0, heuristic)

    if meta["is_lookalike"]:
        return max(0.75, (0.30 * ml_prob) + (0.70 * heuristic))

    is_clean_pattern = (
        meta["has_https"] == 1
        and meta["has_ip"] == 0
        and meta["has_at"] == 0
        and meta["keyword_hits"] == 0
        and meta["has_risky_tld"] == 0
    )
    if is_clean_pattern:
        final_score = (0.15 * ml_prob) + (0.85 * heuristic)
    else:
        final_score = (0.40 * ml_prob) + (0.60 * heuristic)

    return max(0.0, min(1.0, final_score))

@app.route("/analyze-url", methods=["POST"])
def analyze_url():
    data = request.get_json(silent=True) or {}
    original_url = str(data.get("url", "")).strip()
    if not original_url:
        return jsonify({"error": "URL tidak boleh kosong"}), 400

    final_url, was_unshortened, unshorten_err = unshorten_url(original_url)
    feats, indicators, meta = extract_features(final_url)

    if was_unshortened:
        indicators.insert(0, f"Pautan dipendekkan Ã¢â‚¬â€ menghala ke: {final_url}")
    elif unshorten_err:
        indicators.insert(0, "Pautan pendek gagal dibongkar (mungkin tamat tempoh / disekat)")

    X_input = pd.DataFrame([[feats[col] for col in feature_cols]], columns=feature_cols)
    ml_prob = float(model.predict_proba(X_input)[0][1])
    score = compute_hybrid_score(ml_prob, meta)

    if (not was_unshortened) and unshorten_err:
        score = max(score, 0.45)

    # Bina langkah berjaga-jaga yang spesifik
    advice = []
    if score >= 0.65:
        risk = "HIGH"
        advice.append("Jangan masukkan kata laluan, nombor kad, atau kod OTP.")
        advice.append("Tutup pautan ini dengan segera dan jangan muat turun sebarang fail.")
        if meta["is_lookalike"]:
            advice.append(f"Taip alamat rasmi '{meta['lookalike_target']}' secara manual di pelayar atau guna aplikasi rasmi.")
        if was_unshortened:
            advice.append("Berhati-hati dengan pautan pendek (shortener) yang menyembunyikan domain sebenar.")
    elif score >= 0.35:
        risk = "MEDIUM"
        advice.append("Semak semula ejaan domain dengan teliti sebelum log masuk.")
        advice.append("Jangan klik jika anda menerima pautan ini daripada penghantar yang tidak dikenali.")
    else:
        risk = "LOW"
        advice.append("Sentiasa pastikan alamat laman web betul sebelum log masuk.")
        advice.append("Keputusan ini ialah penunjuk risiko, bukan jaminan keselamatan 100%.")

    return jsonify({
        "url": original_url,
        "resolved_url": final_url,
        "was_unshortened": was_unshortened,
        "risk_level": risk,
        "score": round(score, 4),
        "ml_score": round(ml_prob, 4),
        "indicators": indicators,
        "advice": advice,
        "precautions": advice,
        "disclaimer": "Keputusan ini adalah penilaian risiko automatik dan bukan jaminan keselamatan mutlak."
    })


import hashlib
import math
from collections import Counter

MAX_FILE_SIZE = 10 * 1024 * 1024  # 10 MB (FR-FIL-01)

DANGEROUS_EXTENSIONS = (".exe", ".apk", ".bat", ".cmd", ".ps1", ".vbs", ".js", ".jar", ".scr", ".msi", ".com")
ARCHIVE_EXTENSIONS = (".zip", ".rar", ".7z", ".tar", ".gz")
DOCUMENT_MACRO_EXTENSIONS = (".docm", ".xlsm", ".pptm")

# Signature magic bytes asas (tanpa execute fail)
MAGIC_SIGNATURES = [
    (b"MZ", "Windows Executable (PE/EXE/DLL)"),
    (b"\x7fELF", "Linux Executable (ELF)"),
    (b"PK\x03\x04", "ZIP / APK / Office Document"),
    (b"%PDF", "PDF Document"),
    (b"\x89PNG\r\n\x1a\n", "PNG Image"),
    (b"\xff\xd8\xff", "JPEG Image"),
    (b"GIF87a", "GIF Image"),
    (b"GIF89a", "GIF Image"),
]

def calculate_entropy(data: bytes) -> float:
    if not data:
        return 0.0
    counts = Counter(data)
    length = len(data)
    return -sum((c / length) * math.log2(c / length) for c in counts.values())

def detect_magic_type(data: bytes) -> str:
    for sig, label in MAGIC_SIGNATURES:
        if data.startswith(sig):
            return label
    return "Unknown / Plain Text / Binary"

@app.route("/analyze-file", methods=["POST"])
def analyze_file():
    if "file" not in request.files:
        return jsonify({"error": "Tiada fail yang dimuat naik."}), 400

    uploaded = request.files["file"]
    filename = (uploaded.filename or "").strip()
    if not filename:
        return jsonify({"error": "Nama fail tidak sah atau tiada fail dipilih."}), 400

    raw_bytes = uploaded.read()
    size_bytes = len(raw_bytes)
    if size_bytes == 0:
        return jsonify({"error": "Fail kosong (0 bytes) tidak boleh dianalisis."}), 400
    if size_bytes > MAX_FILE_SIZE:
        return jsonify({"error": "Saiz fail melebihi had maksimum 10 MB."}), 400

    lower_name = filename.lower()
    sha256_hash = hashlib.sha256(raw_bytes).hexdigest()
    entropy = calculate_entropy(raw_bytes)
    magic_type = detect_magic_type(raw_bytes)

    score = 0.0
    indicators = []

    # 1. Semak extension berbahaya
    if lower_name.endswith(DANGEROUS_EXTENSIONS):
        score += 0.65
        indicators.append(f"Jenis fail berisiko tinggi dikesan ({lower_name.split('.')[-1].upper()})")
    elif lower_name.endswith(DOCUMENT_MACRO_EXTENSIONS):
        score += 0.45
        indicators.append("Dokumen Office yang menyokong makro (boleh mengandungi skrip berbahaya)")
    elif lower_name.endswith(ARCHIVE_EXTENSIONS):
        score += 0.25
        indicators.append("Fail arkib/mampat â€” kerap digunakan untuk menyembunyikan fail berbahaya")

    # 2. Semak double extension (contoh: invois.pdf.exe atau jemputan.jpg.apk)
    parts = lower_name.split(".")
    if len(parts) >= 3 and any(("." + parts[-1]) == ext for ext in DANGEROUS_EXTENSIONS):
        score += 0.25
        indicators.append("Taktik penyamaran 'double extension' dikesan pada nama fail")

    # 3. Semak ketidakpadanan magic bytes vs extension (spoofing)
    is_exe_magic = magic_type in ("Windows Executable (PE/EXE/DLL)", "Linux Executable (ELF)")
    if is_exe_magic and not lower_name.endswith((".exe", ".dll", ".elf", ".msi", ".scr", ".com")):
        score += 0.60
        indicators.append("AMARAN: Kandungan sebenar ialah fail boleh laku (executable) walaupun nama fail disamar!")

    if lower_name.endswith((".jpg", ".jpeg", ".png", ".pdf")) and magic_type == "ZIP / APK / Office Document":
        score += 0.55
        indicators.append("AMARAN: Kandungan fail berbentuk arkib/APK walaupun dinamakan sebagai imej/PDF!")

    # 4. Semak Shannon Entropy (fail packed/encrypted)
    if entropy >= 7.5 and not lower_name.endswith((".jpg", ".jpeg", ".png", ".gif", ".zip", ".rar", ".7z")):
        score += 0.20
        indicators.append(f"Entropi tinggi ({entropy:.2f}/8.0) â€” kemungkinan fail dipadatkan atau dikaburkan (obfuscated)")

    # 5. Semak nama fail di dalam arkib ZIP (statik dalam memori, tanpa ekstrak/execute)
    if magic_type == "ZIP / APK / Office Document" or lower_name.endswith(".zip"):
        try:
            with zipfile.ZipFile(io.BytesIO(raw_bytes)) as zf:
                bad_inner = [
                    name for name in zf.namelist()
                    if name.lower().endswith(DANGEROUS_EXTENSIONS)
                ]
                if bad_inner:
                    score += 0.55
                    sample = ", ".join(bad_inner[:3])
                    indicators.append(f"Fail berisiko tinggi dikesan di dalam arkib ZIP: {sample}")
        except zipfile.BadZipFile:
            indicators.append("Struktur arkib ZIP rosak atau tidak sah")

    if not indicators:
        indicators.append("Tiada petunjuk fail berbahaya yang ketara daripada analisis statik")

    score = min(1.0, score)

    advice = []
    if score >= 0.65:
        risk = "HIGH"
        advice.append("Jangan buka, pasang, atau jalankan fail ini pada peranti anda.")
        advice.append("Padam fail ini dengan segera jika diterima daripada sumber yang tidak dikenali.")
        advice.append("Jangan benarkan pemasangan aplikasi dari 'Unknown Sources' (APK).")
    elif score >= 0.35:
        risk = "MEDIUM"
        advice.append("Pastikan anda benar-benar mengenali penghantar sebelum membuka fail ini.")
        advice.append("Jangan aktifkan 'Enable Content' atau makro dalam dokumen Office.")
    else:
        risk = "LOW"
        advice.append("Sentiasa berhati-hati dan pastikan perisian antivirus peranti anda dikemas kini.")
        advice.append("Keputusan ini ialah penunjuk risiko statik, bukan jaminan keselamatan 100%.")

    return jsonify({
        "filename": filename,
        "size_bytes": size_bytes,
        "sha256": sha256_hash,
        "magic_type": magic_type,
        "entropy": round(entropy, 2),
        "risk_level": risk,
        "score": round(score, 4),
        "indicators": indicators,
        "advice": advice,
        "precautions": advice,
        "disclaimer": "Fail dianalisis secara statik tanpa dijalankan (no execution). Keputusan bukan jaminan keselamatan mutlak."
    })
if __name__ == "__main__":
    app.run(host="127.0.0.1", port=5000, debug=True)