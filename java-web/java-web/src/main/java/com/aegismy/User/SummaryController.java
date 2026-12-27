package com.aegismy.User;

import com.aegismy.model.EvidenceItem;
import com.aegismy.model.IncidentRecord;
import com.aegismy.repository.EvidenceItemRepository;
import com.aegismy.repository.IncidentRecordRepository;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfWriter;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Controller
@RequestMapping("/incidents")
public class SummaryController {

    @Autowired
    private IncidentRecordRepository incidentRecordRepository;

    @Autowired
    private EvidenceItemRepository evidenceItemRepository;

    @Autowired
    private UserRepository userRepository;

    private User getLoggedInUser(HttpSession session) {
        Object userObj = session.getAttribute("user");
        if (userObj instanceof User) {
            return (User) userObj;
        }
        Object userIdObj = session.getAttribute("userId");
        if (userIdObj instanceof Long) {
            return userRepository.findById((Long) userIdObj).orElse(null);
        }
        Object emailObj = session.getAttribute("userEmail");
        if (emailObj instanceof String) {
            return userRepository.findByEmail((String) emailObj).orElse(null);
        }
        return null;
    }

    private String formatEvidenceLabel(EvidenceItem ev, boolean isMalay) {
        String type = ev.getItemType() != null ? ev.getItemType().toUpperCase() : "FILE";
        String contentType = ev.getContentType() != null ? ev.getContentType().toLowerCase() : "";

        if ("LINK".equals(type)) {
            return isMalay ? "Pautan / URL" : "Link / URL";
        } else if ("NOTE".equals(type)) {
            return isMalay ? "Nota Teks" : "Text Note";
        } else if (contentType.startsWith("image/")) {
            return isMalay ? "Tangkap Layar / Imej" : "Screenshot / Image";
        } else if ("application/pdf".equals(contentType)) {
            return isMalay ? "Dokumen / Resit PDF" : "Document / Receipt PDF";
        } else if (contentType.startsWith("video/")) {
            return isMalay ? "Rakaman Video" : "Video Recording";
        } else if ("text/plain".equals(contentType)) {
            return isMalay ? "Fail Teks (TXT)" : "Text File (TXT)";
        }
        return isMalay ? "Fail Bukti" : "Evidence File";
    }

    private String buildFormalStatement(IncidentRecord inc, boolean isMalay) {
        String dateStr = inc.getIncidentDate() != null ? inc.getIncidentDate().toString() : (isMalay ? "[TARIKH]" : "[DATE]");
        String platform = (inc.getPlatformUsed() != null && !inc.getPlatformUsed().isBlank())
                ? inc.getPlatformUsed().trim().toUpperCase()
                : (isMalay ? "[PLATFORM]" : "[PLATFORM]");
        String suspect = (inc.getOtherPartyIdentifier() != null && !inc.getOtherPartyIdentifier().isBlank())
                ? inc.getOtherPartyIdentifier().trim()
                : (isMalay ? "[AKAUN/NO. TELEFON SUSPEK]" : "[SUSPECT ACCOUNT/PHONE NO.]");
        String desc = inc.getDescription() != null ? inc.getDescription().trim() : "-";
        String type = inc.getIncidentType() != null ? inc.getIncidentType().toLowerCase() : "";

        if (isMalay) {
            String opening = String.format(
                    "PADA %s, JAM LEBIH KURANG [MASA KEJADIAN], SEMASA SAYA BERADA DI [LOKASI SEMASA KEJADIAN], ",
                    dateStr
            );
            if (type.contains("sextortion") || type.contains("extortion") || type.contains("deepfake")) {
                return opening + String.format(
                        "SAYA TELAH MENERIMA MESEJ UGUTAN MELALUI APLIKASI %s DARIPADA AKAUN %s. " +
                        "KETERANGAN KEJADIAN: %s. " +
                        "SAYA MEMBUAT LAPORAN INI UNTUK TINDAKAN SIASATAN LANJUT PIHAK POLIS (PDRM) DAN SKMM (MCMC) SERTA TUJUAN KESELAMATAN DIRI.",
                        platform, suspect, desc.toUpperCase()
                );
            } else if (type.contains("scam") || type.contains("phishing")) {
                String amount = inc.getAmountInvolved() != null ? "RM " + inc.getAmountInvolved() : "TIADA BAYARAN DIREKODKAN";
                return opening + String.format(
                        "SAYA TELAH BERURUSAN / MENERIMA TAWARAN MENCURIGAKAN MELALUI %s DARIPADA %s MELIBATKAN JUMLAH %s. " +
                        "KETERANGAN KEJADIAN: %s. " +
                        "SAYA MEMBUAT LAPORAN INI UNTUK TINDAKAN SIASATAN LANJUT PIHAK POLIS (PDRM) DAN NSRC 997.",
                        platform, suspect, amount, desc.toUpperCase()
                );
            } else if (type.contains("bully") || type.contains("harassment")) {
                return opening + String.format(
                        "SAYA TELAH MENERIMA GANGGUAN / BULI SIBER MELALUI %s DARIPADA AKAUN %s. " +
                        "KETERANGAN KEJADIAN: %s. " +
                        "SAYA MEMBUAT LAPORAN INI UNTUK TINDAKAN SIASATAN LANJUT PIHAK POLIS (PDRM) DAN SKMM (MCMC).",
                        platform, suspect, desc.toUpperCase()
                );
            } else if (type.contains("hack") || type.contains("takeover")) {
                return opening + String.format(
                        "SAYA MENYEDARI AKAUN %s SAYA TELAH DIAKSES TANPA KEBENARAN / DIGODAM (PIHAK BERKAITAN: %s). " +
                        "KETERANGAN KEJADIAN: %s. " +
                        "SAYA MEMBUAT LAPORAN INI UNTUK TUJUAN REKOD, KESELAMATAN DIRI DAN TINDAKAN LANJUT PIHAK BERKUASA.",
                        platform, suspect, desc.toUpperCase()
                );
            }
            return opening + String.format(
                    "SATU INSIDEN SIBER TELAH BERLAKU MELIBATKAN %s (%s). " +
                    "KETERANGAN KEJADIAN: %s. " +
                    "SAYA MEMBUAT LAPORAN INI UNTUK TINDAKAN LANJUT PIHAK BERKUASA YANG BERKENAAN.",
                    platform, suspect, desc.toUpperCase()
            );
        } else {
            String opening = String.format(
                    "ON %s, AT APPROXIMATELY [TIME OF INCIDENT], WHILE I WAS AT [LOCATION AT TIME OF INCIDENT], ",
                    dateStr
            );
            if (type.contains("sextortion") || type.contains("extortion") || type.contains("deepfake")) {
                return opening + String.format(
                        "I RECEIVED THREATENING MESSAGES VIA %s FROM ACCOUNT %s. " +
                        "INCIDENT DETAILS: %s. " +
                        "I AM MAKING THIS REPORT FOR FURTHER INVESTIGATION BY THE POLICE (PDRM) AND MCMC, AND FOR MY PERSONAL SAFETY.",
                        platform, suspect, desc.toUpperCase()
                );
            } else if (type.contains("scam") || type.contains("phishing")) {
                String amount = inc.getAmountInvolved() != null ? "RM " + inc.getAmountInvolved() : "NO PAYMENT RECORDED";
                return opening + String.format(
                        "I INTERACTED WITH / RECEIVED A SUSPICIOUS OFFER VIA %s FROM %s INVOLVING %s. " +
                        "INCIDENT DETAILS: %s. " +
                        "I AM MAKING THIS REPORT FOR FURTHER INVESTIGATION BY THE POLICE (PDRM) AND NSRC 997.",
                        platform, suspect, amount, desc.toUpperCase()
                );
            } else if (type.contains("bully") || type.contains("harassment")) {
                return opening + String.format(
                        "I EXPERIENCED ONLINE HARASSMENT / CYBERBULLYING VIA %s FROM ACCOUNT %s. " +
                        "INCIDENT DETAILS: %s. " +
                        "I AM MAKING THIS REPORT FOR FURTHER INVESTIGATION BY THE POLICE (PDRM) AND MCMC.",
                        platform, suspect, desc.toUpperCase()
                );
            } else if (type.contains("hack") || type.contains("takeover")) {
                return opening + String.format(
                        "I DISCOVERED MY %s ACCOUNT WAS ACCESSED WITHOUT AUTHORISATION / COMPROMISED (RELATED PARTY: %s). " +
                        "INCIDENT DETAILS: %s. " +
                        "I AM MAKING THIS REPORT FOR RECORD, PERSONAL SAFETY, AND FURTHER ACTION BY THE AUTHORITIES.",
                        platform, suspect, desc.toUpperCase()
                );
            }
            return opening + String.format(
                    "A CYBER INCIDENT OCCURRED INVOLVING %s (%s). " +
                    "INCIDENT DETAILS: %s. " +
                    "I AM MAKING THIS REPORT FOR FURTHER ACTION BY THE RELEVANT AUTHORITIES.",
                    platform, suspect, desc.toUpperCase()
            );
        }
    }

    // S1: Papar preview ringkasan insiden (FR-SUM-02)
    @GetMapping("/{id}/summary")
    public String viewSummary(@PathVariable Long id,
                              Locale locale,
                              HttpSession session,
                              Model model,
                              RedirectAttributes redirectAttributes) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }

        boolean isMalay = "ms".equalsIgnoreCase(locale.getLanguage());

        Optional<IncidentRecord> opt = incidentRecordRepository.findByIdAndUserId(id, currentUser.getId());
        if (opt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    isMalay ? "Rekod insiden tidak dijumpai atau tiada akses." : "Incident record not found or access denied.");
            return "redirect:/incidents";
        }

        IncidentRecord incident = opt.get();
        if (incident.getIncidentType() == null || incident.getIncidentType().trim().isEmpty()
                || incident.getIncidentDate() == null
                || incident.getDescription() == null || incident.getDescription().trim().isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    isMalay ? "Sila lengkapkan butiran wajib rekod insiden sebelum menjana ringkasan."
                            : "Please complete all required incident details before generating a summary.");
            return "redirect:/incidents/" + id;
        }

        List<EvidenceItem> evidenceItems =
                evidenceItemRepository.findByIncidentIdOrderByEvidenceDateAsc(incident.getId());

        model.addAttribute("incident", incident);
        model.addAttribute("evidenceItems", evidenceItems);
        model.addAttribute("formalStatement", buildFormalStatement(incident, isMalay));
        return "incident-summary";
    }

    // S2: Eksport ringkasan sebagai PDF tanpa embed fail bukti (FR-SUM-03, FR-SUM-04)
    @GetMapping("/{id}/summary/pdf")
    public ResponseEntity<Resource> exportSummaryPdf(@PathVariable Long id,
                                                     Locale locale,
                                                     HttpSession session) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return ResponseEntity.status(401).build();
        }

        Optional<IncidentRecord> opt = incidentRecordRepository.findByIdAndUserId(id, currentUser.getId());
        if (opt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        boolean isMalay = "ms".equalsIgnoreCase(locale.getLanguage());
        IncidentRecord incident = opt.get();
        List<EvidenceItem> evidenceItems =
                evidenceItemRepository.findByIncidentIdOrderByEvidenceDateAsc(incident.getId());

        File tempPdf = null;
        try {
            tempPdf = Files.createTempFile("aegismy-summary-" + id + "-", ".pdf").toFile();

            Document document = new Document(PageSize.A4, 50, 50, 50, 50);
            PdfWriter.getInstance(document, new FileOutputStream(tempPdf));
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font headingFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10);
            Font noteFont = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 9);

            String docTitle = isMalay
                    ? "AegisMY — Ringkasan Insiden #" + incident.getId()
                    : "AegisMY — Incident Summary #" + incident.getId();
            document.add(new Paragraph(docTitle, titleFont));
            document.add(new Paragraph(" "));

            // Butiran Insiden
            document.add(new Paragraph(isMalay ? "Butiran Insiden" : "Incident Details", headingFont));
            document.add(new Paragraph((isMalay ? "Jenis: " : "Type: ") + incident.getIncidentType(), bodyFont));
            document.add(new Paragraph((isMalay ? "Tarikh: " : "Date: ") + incident.getIncidentDate(), bodyFont));
            document.add(new Paragraph((isMalay ? "Platform: " : "Platform: ") + (incident.getPlatformUsed() != null && !incident.getPlatformUsed().isBlank() ? incident.getPlatformUsed() : "-"), bodyFont));
            document.add(new Paragraph((isMalay ? "Akaun / Telefon Pihak Lain: " : "Other Party Account / Phone: ") + (incident.getOtherPartyIdentifier() != null && !incident.getOtherPartyIdentifier().isBlank() ? incident.getOtherPartyIdentifier() : "-"), bodyFont));
            document.add(new Paragraph((isMalay ? "Jumlah Terlibat: " : "Amount Involved: ") + (incident.getAmountInvolved() != null ? "RM " + incident.getAmountInvolved() : "-"), bodyFont));
            document.add(new Paragraph(" "));

            // Draf Kenyataan Formal
            document.add(new Paragraph(
                    isMalay ? "Draf Kenyataan Formal (Sedia untuk Rujukan Laporan PDRM)" : "Formal Statement Draft (Reference for PDRM Report)",
                    headingFont
            ));
            document.add(new Paragraph(buildFormalStatement(incident, isMalay), bodyFont));
            document.add(new Paragraph(" "));

            // Nota Asal Pengguna
            document.add(new Paragraph(isMalay ? "Kronologi / Nota Asal" : "Original Chronology / Notes", headingFont));
            document.add(new Paragraph(incident.getDescription(), bodyFont));
            document.add(new Paragraph(" "));

            // Senarai Bukti Digital
            document.add(new Paragraph(
                    isMalay ? "Senarai Bukti Digital (tanpa fail fizikal)" : "Digital Evidence List (binaries not embedded)",
                    headingFont
            ));
            if (evidenceItems.isEmpty()) {
                document.add(new Paragraph(
                        isMalay ? "- Tiada bukti direkodkan." : "- No evidence recorded.",
                        bodyFont
                ));
            } else {
                for (EvidenceItem ev : evidenceItems) {
                    String label = formatEvidenceLabel(ev, isMalay);
                    String line = String.format("• [%s] (%s) %s", ev.getEvidenceDate(), label, ev.getDescription());
                    document.add(new Paragraph(line, bodyFont));
                }
            }
            document.add(new Paragraph(" "));

            // Saluran Laporan Rasmi
            document.add(new Paragraph(isMalay ? "Saluran Laporan Rasmi" : "Official Reporting Channels", headingFont));
            if (isMalay) {
                document.add(new Paragraph("• PDRM (Polis Diraja Malaysia) — Balai polis berhampiran", bodyFont));
                document.add(new Paragraph("• NSRC 997 — National Scam Response Centre", bodyFont));
                document.add(new Paragraph("• MCMC — Suruhanjaya Komunikasi dan Multimedia Malaysia", bodyFont));
                document.add(new Paragraph("• Cyber999 — CyberSecurity Malaysia (MyCERT)", bodyFont));
            } else {
                document.add(new Paragraph("• PDRM (Royal Malaysia Police) — Nearest police station", bodyFont));
                document.add(new Paragraph("• NSRC 997 — National Scam Response Centre", bodyFont));
                document.add(new Paragraph("• MCMC — Malaysian Communications and Multimedia Commission", bodyFont));
                document.add(new Paragraph("• Cyber999 — CyberSecurity Malaysia (MyCERT)", bodyFont));
            }
            document.add(new Paragraph(" "));

            // Notis Penafian
            String disclaimer = isMalay
                    ? "Notis: Ringkasan ini adalah untuk rujukan peribadi dan persediaan laporan sahaja. Ia bukan laporan polis rasmi dan AegisMY tidak menghantar laporan bagi pihak pengguna. Maklumat peribadi seperti no. kad pengenalan (MyKad) dan alamat rumah tidak disimpan oleh sistem — sila berikan terus kepada pegawai polis di kaunter balai."
                    : "Notice: This summary is for personal reference and reporting preparation only. It is not an official police report, and AegisMY does not submit reports on your behalf. Personal details such as IC/MyKad number and home address are not stored by the system — please provide them directly to the police officer at the station.";
            document.add(new Paragraph(disclaimer, noteFont));

            document.close();

            File finalTempPdf = tempPdf;
            FilterInputStream autoDeleteStream = new FilterInputStream(new FileInputStream(finalTempPdf)) {
                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        finalTempPdf.delete(); // FR-SUM-04: padam fail sementara sejurus dihantar
                    }
                }
            };

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"AegisMY-Incident-" + id + "-Summary.pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(new InputStreamResource(autoDeleteStream));

        } catch (Exception e) {
            if (tempPdf != null && tempPdf.exists()) {
                tempPdf.delete(); // FR-SUM-04: padam fail sementara jika gagal
            }
            return ResponseEntity.internalServerError().build();
        }
    }
}