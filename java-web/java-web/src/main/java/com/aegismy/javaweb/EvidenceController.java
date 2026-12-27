package com.aegismy.javaweb;

import com.aegismy.model.EvidenceItem;
import com.aegismy.model.IncidentRecord;
import com.aegismy.User.User; // pastikan pakej User betul (contoh: com.aegismy.model.User atau com.aegismy.javaweb.User)
import com.aegismy.repository.EvidenceItemRepository;
import com.aegismy.repository.IncidentRecordRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Controller
public class EvidenceController {

    private static final long MAX_FILE_SIZE = 25L * 1024 * 1024; // 25 MB (FR-EVD-02)

    private final EvidenceItemRepository evidenceRepo;
    private final IncidentRecordRepository incidentRepo;

    @Value("${aegismy.upload.dir:uploads/evidence}")
    private String uploadDir;

    public EvidenceController(EvidenceItemRepository evidenceRepo,
                              IncidentRecordRepository incidentRepo) {
        this.evidenceRepo = evidenceRepo;
        this.incidentRepo = incidentRepo;
    }

    /**
     * Tambah item bukti baharu (FILE, LINK, atau NOTE) ke dalam rekod insiden.
     */
    @PostMapping("/incidents/{incidentId}/evidence/add")
    public String addEvidence(@PathVariable Long incidentId,
                              @RequestParam String itemType,
                              @RequestParam(required = false) MultipartFile evidenceFile,
                              @RequestParam(required = false) String contentValue,
                              @RequestParam LocalDate evidenceDate,
                              @RequestParam String description,
                              HttpSession session,
                              RedirectAttributes redirectAttributes) {

        User user = (User) session.getAttribute("user");
        if (user == null) {
            return "redirect:/login";
        }

        Optional<IncidentRecord> incidentOpt = incidentRepo.findById(incidentId);
        if (incidentOpt.isEmpty() || !incidentOpt.get().getUser().getId().equals(user.getId())) {
            redirectAttributes.addFlashAttribute("evidenceError", "Rekod insiden tidak dijumpai atau akses ditolak.");
            return "redirect:/incidents";
        }

        if (description == null || description.trim().isEmpty()) {
            redirectAttributes.addFlashAttribute("evidenceError", "Penerangan bukti wajib diisi.");
            return "redirect:/incidents/" + incidentId;
        }

        IncidentRecord incident = incidentOpt.get();
        EvidenceItem item = new EvidenceItem();
        item.setIncident(incident);
        item.setItemType(itemType.toUpperCase());
        item.setEvidenceDate(evidenceDate);
        item.setDescription(description.trim());

        if ("FILE".equalsIgnoreCase(itemType)) {
            if (evidenceFile == null || evidenceFile.isEmpty()) {
                redirectAttributes.addFlashAttribute("evidenceError", "Sila pilih fail bukti untuk dimuat naik.");
                return "redirect:/incidents/" + incidentId;
            }
            if (evidenceFile.getSize() > MAX_FILE_SIZE) {
                redirectAttributes.addFlashAttribute("evidenceError", "Saiz fail melebihi had maksimum 25 MB.");
                return "redirect:/incidents/" + incidentId;
            }

            // Semakan magic bytes (content-based validation)
            String detectedType;
            try {
                detectedType = detectAllowedFileType(evidenceFile);
            } catch (IOException e) {
                redirectAttributes.addFlashAttribute("evidenceError", "Gagal membaca kandungan fail.");
                return "redirect:/incidents/" + incidentId;
            }

            if (detectedType == null) {
                redirectAttributes.addFlashAttribute("evidenceError",
                        "Jenis fail tidak disokong atau berbahaya. Hanya JPG, PNG, PDF, MP4, atau TXT dibenarkan.");
                return "redirect:/incidents/" + incidentId;
            }

            String originalName = evidenceFile.getOriginalFilename() != null
                    ? Paths.get(evidenceFile.getOriginalFilename()).getFileName().toString()
                    : "evidence";
            String extension = getExtensionForMime(detectedType);
            String storedName = UUID.randomUUID() + extension;

            try {
                Path targetDir = Paths.get(uploadDir).toAbsolutePath().normalize();
                Files.createDirectories(targetDir);
                Path targetPath = targetDir.resolve(storedName);
                try (InputStream is = evidenceFile.getInputStream()) {
                    Files.copy(is, targetPath, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                redirectAttributes.addFlashAttribute("evidenceError", "Gagal menyimpan fail bukti ke storan.");
                return "redirect:/incidents/" + incidentId;
            }

            item.setOriginalFilename(originalName);
            item.setStoredFilename(storedName);
            item.setContentType(detectedType);

        } else if ("LINK".equalsIgnoreCase(itemType) || "NOTE".equalsIgnoreCase(itemType)) {
            if (contentValue == null || contentValue.trim().isEmpty()) {
                redirectAttributes.addFlashAttribute("evidenceError", "Sila masukkan pautan atau teks nota bukti.");
                return "redirect:/incidents/" + incidentId;
            }
            item.setContentValue(contentValue.trim());
        } else {
            redirectAttributes.addFlashAttribute("evidenceError", "Jenis item bukti tidak sah.");
            return "redirect:/incidents/" + incidentId;
        }

        evidenceRepo.save(item);
        redirectAttributes.addFlashAttribute("evidenceSuccess", "Bukti berjaya ditambah secara peribadi.");
        return "redirect:/incidents/" + incidentId;
    }

    /**
     * Jana token sementara 15 minit untuk membuka fail bukti asal (FR-EVD-07).
     */
    @GetMapping("/incidents/{incidentId}/evidence/{evidenceId}/open")
    public String generateTempLink(@PathVariable Long incidentId,
                                   @PathVariable Long evidenceId,
                                   HttpSession session,
                                   RedirectAttributes redirectAttributes) {

        User user = (User) session.getAttribute("user");
        if (user == null) {
            return "redirect:/login";
        }

        Optional<EvidenceItem> itemOpt = evidenceRepo.findById(evidenceId);
        if (itemOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("evidenceError", "Item bukti tidak dijumpai.");
            return "redirect:/incidents/" + incidentId;
        }

        EvidenceItem item = itemOpt.get();
        if (!item.getIncident().getId().equals(incidentId)
                || !item.getIncident().getUser().getId().equals(user.getId())) {
            redirectAttributes.addFlashAttribute("evidenceError", "Akses ditolak.");
            return "redirect:/incidents";
        }

        if (!"FILE".equalsIgnoreCase(item.getItemType()) || item.getStoredFilename() == null) {
            redirectAttributes.addFlashAttribute("evidenceError", "Item ini bukan fail yang boleh dibuka.");
            return "redirect:/incidents/" + incidentId;
        }

        String token = UUID.randomUUID().toString();
        item.setTempToken(token);
        item.setTokenExpiresAt(LocalDateTime.now().plusMinutes(15));
        evidenceRepo.save(item);

        return "redirect:/evidence/view/" + token;
    }

    /**
     * Papar / muat turun fail bukti menggunakan token sementara (sah 15 minit).
     */
    @GetMapping("/evidence/view/{token}")
    public ResponseEntity<Resource> viewByTempToken(@PathVariable String token,
                                                    HttpSession session) {
        User user = (User) session.getAttribute("user");
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Optional<EvidenceItem> itemOpt = evidenceRepo.findByTempToken(token);
        if (itemOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        EvidenceItem item = itemOpt.get();
        // Semak pemilik
        if (!item.getIncident().getUser().getId().equals(user.getId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        // Semak tarikh luput 15 minit
        if (item.getTokenExpiresAt() == null || LocalDateTime.now().isAfter(item.getTokenExpiresAt())) {
            return ResponseEntity.status(HttpStatus.GONE).build();
        }

        try {
            Path filePath = Paths.get(uploadDir).toAbsolutePath().normalize()
                    .resolve(item.getStoredFilename()).normalize();
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                return ResponseEntity.notFound().build();
            }

            String mime = item.getContentType() != null ? item.getContentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
            String disposition = mime.equals("text/plain") || mime.startsWith("image/") || mime.equals("application/pdf") || mime.equals("video/mp4")
                    ? "inline"
                    : "attachment";

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + item.getOriginalFilename() + "\"")
                    .header("X-Content-Type-Options", "nosniff")
                    .contentType(MediaType.parseMediaType(mime))
                    .body(resource);

        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Padam item bukti dan fail fizikal daripada storan (FR-EVD-05).
     */
    @PostMapping("/incidents/{incidentId}/evidence/{evidenceId}/delete")
    public String deleteEvidence(@PathVariable Long incidentId,
                                 @PathVariable Long evidenceId,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {

        User user = (User) session.getAttribute("user");
        if (user == null) {
            return "redirect:/login";
        }

        Optional<EvidenceItem> itemOpt = evidenceRepo.findById(evidenceId);
        if (itemOpt.isPresent()) {
            EvidenceItem item = itemOpt.get();
            if (item.getIncident().getId().equals(incidentId)
                    && item.getIncident().getUser().getId().equals(user.getId())) {

                if (item.getStoredFilename() != null) {
                    try {
                        Path filePath = Paths.get(uploadDir).toAbsolutePath().normalize()
                                .resolve(item.getStoredFilename()).normalize();
                        Files.deleteIfExists(filePath);
                    } catch (IOException ignored) {
                    }
                }
                evidenceRepo.delete(item);
                redirectAttributes.addFlashAttribute("evidenceSuccess", "Item bukti berjaya dipadam.");
            } else {
                redirectAttributes.addFlashAttribute("evidenceError", "Akses ditolak.");
            }
        }
        return "redirect:/incidents/" + incidentId;
    }

    /**
     * Semakan kandungan fail (magic bytes) untuk JPG, PNG, PDF, MP4, dan TXT.
     * Menolak fail executable (MZ) dan APK/ZIP.
     */
    private String detectAllowedFileType(MultipartFile file) throws IOException {
        byte[] header = new byte[12];
        int bytesRead;
        try (InputStream is = file.getInputStream()) {
            bytesRead = is.read(header);
        }
        if (bytesRead <= 0) {
            return null;
        }

        // Tolak EXE/DLL (MZ)
        if (bytesRead >= 2 && header[0] == 'M' && header[1] == 'Z') {
            return null;
        }
        // Tolak ZIP/APK/JAR (PK\x03\x04)
        if (bytesRead >= 4 && header[0] == 'P' && header[1] == 'K' && header[2] == 0x03 && header[3] == 0x04) {
            return null;
        }
        // JPEG: FF D8 FF
        if (bytesRead >= 3 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // PNG: 89 50 4E 47
        if (bytesRead >= 4 && (header[0] & 0xFF) == 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47) {
            return "image/png";
        }
        // PDF: %PDF
        if (bytesRead >= 4 && header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F') {
            return "application/pdf";
        }
        // MP4: 'ftyp' pada byte 4..7
        if (bytesRead >= 8 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') {
            return "video/mp4";
        }
        // TXT: pastikan sambungan .txt dan bukan fail binari
        String name = file.getOriginalFilename();
        if (name != null && name.toLowerCase().endsWith(".txt")) {
            String sample = new String(header, 0, bytesRead, StandardCharsets.UTF_8);
            boolean hasNull = sample.indexOf('\0') >= 0;
            if (!hasNull) {
                return "text/plain";
            }
        }

        return null;
    }

    private String getExtensionForMime(String mime) {
        return switch (mime) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "application/pdf" -> ".pdf";
            case "video/mp4" -> ".mp4";
            case "text/plain" -> ".txt";
            default -> ".bin";
        };
    }
}