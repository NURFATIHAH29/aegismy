package com.aegismy.User;

import com.aegismy.model.EvidenceItem;
import com.aegismy.model.IncidentRecord;
import com.aegismy.repository.EvidenceItemRepository;
import com.aegismy.repository.IncidentRecordRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/incidents")
public class IncidentController {

    @Autowired
    private IncidentRecordRepository incidentRecordRepository;

    @Autowired
    private EvidenceItemRepository evidenceItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Value("${aegismy.upload.dir:uploads/evidence}")
    private String uploadDir;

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

    private List<String> validateIncident(IncidentRecord incident) {
        List<String> errors = new ArrayList<>();
        if (incident.getIncidentType() == null || incident.getIncidentType().trim().isEmpty()) {
            errors.add("Jenis insiden wajib dipilih.");
        }
        if (incident.getIncidentDate() == null) {
            errors.add("Tarikh insiden wajib diisi.");
        }
        if (incident.getDescription() == null || incident.getDescription().trim().isEmpty()) {
            errors.add("Penerangan / kronologi ringkas wajib diisi.");
        }
        return errors;
    }

    // 1. Senarai semua rekod insiden milik pengguna
    @GetMapping
    public String listIncidents(HttpSession session, Model model) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }
        List<IncidentRecord> incidents =
                incidentRecordRepository.findByUserIdOrderByIncidentDateDescCreatedAtDesc(currentUser.getId());
        model.addAttribute("incidents", incidents);
        return "incidents";
    }

    // 2. Papar borang cipta rekod baharu
    @GetMapping("/new")
    public String showCreateForm(HttpSession session, Model model) {
        if (getLoggedInUser(session) == null) {
            return "redirect:/login";
        }
        model.addAttribute("incident", new IncidentRecord());
        model.addAttribute("isEdit", false);
        return "incident-form";
    }

    // 3. Simpan rekod baharu
    @PostMapping
    public String createIncident(@ModelAttribute("incident") IncidentRecord incident,
                                 HttpSession session,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }

        List<String> errors = validateIncident(incident);
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            model.addAttribute("isEdit", false);
            return "incident-form";
        }

        incident.setUser(currentUser);
        IncidentRecord saved = incidentRecordRepository.save(incident);
        redirectAttributes.addFlashAttribute("successMessage", "Rekod insiden berjaya disimpan.");
        return "redirect:/incidents/" + saved.getId();
    }

    // 4. Papar butiran rekod & senarai bukti digital (UC-04)
    @GetMapping("/{id}")
    public String viewIncident(@PathVariable Long id,
                               HttpSession session,
                               Model model,
                               RedirectAttributes redirectAttributes) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }

        Optional<IncidentRecord> opt = incidentRecordRepository.findByIdAndUserId(id, currentUser.getId());
        if (opt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Rekod insiden tidak dijumpai atau tiada akses.");
            return "redirect:/incidents";
        }

        IncidentRecord incident = opt.get();
        List<EvidenceItem> evidenceItems =
                evidenceItemRepository.findByIncidentIdOrderByEvidenceDateAsc(incident.getId());

        model.addAttribute("incident", incident);
        model.addAttribute("evidenceItems", evidenceItems);
        return "incident-detail";
    }

    // 5. Papar borang edit rekod
    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable Long id,
                               HttpSession session,
                               Model model,
                               RedirectAttributes redirectAttributes) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }

        Optional<IncidentRecord> opt = incidentRecordRepository.findByIdAndUserId(id, currentUser.getId());
        if (opt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Rekod insiden tidak dijumpai atau tiada akses.");
            return "redirect:/incidents";
        }

        model.addAttribute("incident", opt.get());
        model.addAttribute("isEdit", true);
        return "incident-form";
    }

    // 6. Kemas kini rekod
    @PostMapping("/{id}/update")
    public String updateIncident(@PathVariable Long id,
                                 @ModelAttribute("incident") IncidentRecord formData,
                                 HttpSession session,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }

        Optional<IncidentRecord> opt = incidentRecordRepository.findByIdAndUserId(id, currentUser.getId());
        if (opt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Rekod insiden tidak dijumpai atau tiada akses.");
            return "redirect:/incidents";
        }

        List<String> errors = validateIncident(formData);
        if (!errors.isEmpty()) {
            formData.setId(id);
            model.addAttribute("errors", errors);
            model.addAttribute("isEdit", true);
            return "incident-form";
        }

        IncidentRecord existing = opt.get();
        existing.setIncidentType(formData.getIncidentType());
        existing.setIncidentDate(formData.getIncidentDate());
        existing.setPlatformUsed(formData.getPlatformUsed());
        existing.setDescription(formData.getDescription());
        existing.setOtherPartyIdentifier(formData.getOtherPartyIdentifier());
        existing.setAmountInvolved(formData.getAmountInvolved());

        incidentRecordRepository.save(existing);
        redirectAttributes.addFlashAttribute("successMessage", "Rekod insiden berjaya dikemas kini.");
        return "redirect:/incidents/" + id;
    }

    // 7. Padam rekod beserta semua bukti digital berkaitan
    @PostMapping("/{id}/delete")
    public String deleteIncident(@PathVariable Long id,
                                 @RequestParam(defaultValue = "false") boolean confirmed,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }

        if (!confirmed) {
            return "redirect:/incidents/" + id;
        }

        Optional<IncidentRecord> opt = incidentRecordRepository.findByIdAndUserId(id, currentUser.getId());
        if (opt.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Rekod insiden tidak dijumpai atau tiada akses.");
            return "redirect:/incidents";
        }

        IncidentRecord incident = opt.get();

        // Padam fail fizikal & rekod bukti dalam DB dahulu
        List<EvidenceItem> evidenceItems =
                evidenceItemRepository.findByIncidentIdOrderByEvidenceDateAsc(incident.getId());
        for (EvidenceItem item : evidenceItems) {
            if (item.getStoredFilename() != null) {
                try {
                    Path filePath = Paths.get(uploadDir).toAbsolutePath().normalize()
                            .resolve(item.getStoredFilename()).normalize();
                    Files.deleteIfExists(filePath);
                } catch (IOException ignored) {
                }
            }
        }
        if (!evidenceItems.isEmpty()) {
            evidenceItemRepository.deleteAll(evidenceItems);
        }

        // Baru padam rekod insiden
        incidentRecordRepository.delete(incident);
        redirectAttributes.addFlashAttribute("successMessage", "Rekod insiden berjaya dipadam.");
        return "redirect:/incidents";
    }
}