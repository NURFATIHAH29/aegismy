# AegisMY — Cyber Risk Assessment & Digital Incident Assistance

AegisMY is a bilingual (English / Bahasa Melayu) Spring Boot web application designed to help users assess cyber risks and prepare structured incident documentation for official reporting in Malaysia.

## Key Features

### Threat & Risk Assessment
- **URL & QR Code Phishing Scanner** — Analyzes suspicious URLs and decodes QR code images as plain text without auto-redirecting.
- **Static File Analyzer** — Inspects uploaded files (magic bytes, entropy, SHA-256 hash) without executing them.
- **Financial Scam Risk Assessment** *(Registered Users)* — Guided checklist with price reality (discount) and ROI calculators for e-commerce and investment scams.

### Digital Incident Assistance (UC-03 to UC-06)
- **Incident Record Management (`UC-03`)** — Create, view, edit, and delete personal cyber incident records.
- **Digital Evidence Vault (`UC-04`)** — Attach and organize screenshots, documents, links, and text notes in chronological order.
- **Incident Summary & PDF Export (`UC-05`)** — Generates a privacy-first summary and downloadable PDF (via OpenPDF) with:
  - Auto-formatted formal statement draft tailored for PDRM reporting.
  - Chronological evidence list without embedding binary files (`FR-SUM-03`).
  - Automatic deletion of temporary PDF files after download (`FR-SUM-04`).
- **Official Reporting Guidance (`UC-06`)** — Category-specific privacy protection steps, evidence preservation checklists, and official Malaysian reporting channels (**PDRM, Cyber999, NSRC 997, MCMC**).

## Privacy & Localization
- **Data Minimization (`NFR-PRIV-03`)** — Sensitive personal details such as IC/MyKad numbers and home addresses are not stored by the system. Users provide them directly to authorities when lodging an official report.
- **Bilingual Support (`NFR-LANG-01`)** — Full English (`en`) and Bahasa Melayu (`ms`) UI and PDF localization via Thymeleaf message bundles.
- **Disclaimer** — AegisMY is for personal reference and reporting preparation only. It does not submit reports on behalf of users.

## Tech Stack
- **Backend:** Java, Spring Boot, Spring MVC, Thymeleaf
- **PDF Generation:** OpenPDF
- **Frontend:** HTML, Tailwind CSS, JavaScript
- **Localization:** `messages.properties` (EN) & `messages_ms.properties` (BM)

## Running Locally
1. Navigate to the Spring Boot directory (`java-web/java-web`).
2. Run the application:
   ```bash
   ./mvnw spring-boot:run
