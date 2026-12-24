import time
import joblib
import pandas as pd
from xgboost import XGBClassifier
from sklearn.model_selection import train_test_split
from sklearn.metrics import accuracy_score, classification_report, confusion_matrix

t0 = time.time()
print("1. Membaca malicious_phish.csv...")
df_raw = pd.read_csv("malicious_phish.csv").dropna(subset=["url", "type"]).copy()
df_raw["url"] = df_raw["url"].astype(str)
df_raw["type"] = df_raw["type"].astype(str).str.lower().str.strip()

# Label: benign -> 0 | phishing, defacement, malware -> 1
df_raw["label"] = (df_raw["type"] != "benign").astype(int)

# Buang http:// atau https:// supaya model tak bias dengan format dataset
urls_clean = (
    df_raw["url"]
    .str.lower()
    .str.strip()
    .str.replace(r"^https?://", "", regex=True)
    .str.replace(r"^www\.", "", regex=True)
)

suspicious_pattern = r"login|verify|update|secure|account|banking|otp|free|bonus|claim|urgent|suspended|pw|mykad"
ip_pattern = r"\b\d{1,3}(?:\.\d{1,3}){3}\b"

print("2. Mengekstrak features (tanpa bias https)...")
X = pd.DataFrame({
    "url_length": urls_clean.str.len(),
    "num_dots": urls_clean.str.count(r"\."),
    "num_hyphens": urls_clean.str.count(r"-"),
    "num_digits": urls_clean.str.count(r"\d"),
    "num_slashes": urls_clean.str.count(r"/"),
    "has_at": urls_clean.str.contains("@", regex=False).astype(int),
    "has_ip": urls_clean.str.contains(ip_pattern, regex=True).astype(int),
    "keyword_hits": urls_clean.str.count(suspicious_pattern),
})
y = df_raw["label"]

X_train, X_test, y_train, y_test = train_test_split(
    X, y, test_size=0.2, random_state=42, stratify=y
)

print("3. Melatih model XGBoost...")
model = XGBClassifier(
    n_estimators=200,
    max_depth=6,
    learning_rate=0.1,
    subsample=0.8,
    colsample_bytree=0.8,
    eval_metric="logloss",
    n_jobs=-1,
    random_state=42
)
model.fit(X_train, y_train)

preds = model.predict(X_test)
print(f"\nXGBoost Accuracy: {accuracy_score(y_test, preds):.4f}")
print("\nClassification Report:")
print(classification_report(y_test, preds, target_names=["Legitimate (0)", "Malicious (1)"]))
print("Confusion Matrix:")
print(confusion_matrix(y_test, preds))

joblib.dump({"model": model, "features": list(X.columns)}, "url_model.pkl")
print(f"\nSelesai! Saved: url_model.pkl ({time.time() - t0:.1f} saat)")