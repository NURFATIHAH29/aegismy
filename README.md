# AegisMY

Platform Penilaian Risiko Siber & Anti-Phishing Malaysia (Prototaip FYP).

## Modul Yang Telah Siap (Public Mode)
- **Smart Link Risk Analyzer (UC-02 S1)**: Model hibrid XGBoost & heuristik, URL unshortener, pengesan domain lookalike Malaysia.
- **File Risk Analyzer (UC-02 S2)**: Analisis statik tanpa pelaksanaan (no execution) untuk fail <= 10MB (magic bytes, entropi, SHA-256, double extension, semakan arkib .zip).

## Cara Jalankan
1. Backend Python (Port 5000): pip install -r requirements.txt && python app.py
2. Frontend Spring Boot (Port 8080): cd java-web && .\mvnw.cmd spring-boot:run
3. Buka http://localhost:8080 di pelayar.
