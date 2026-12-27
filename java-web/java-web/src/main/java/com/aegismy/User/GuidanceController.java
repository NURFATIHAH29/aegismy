package com.aegismy.User;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Arrays;
import java.util.List;

@Controller
public class GuidanceController {

    @Autowired
    private UserRepository userRepository;

    public static class GuidanceType {
        private final String key;
        private final String labelKey;

        public GuidanceType(String key, String labelKey) {
            this.key = key;
            this.labelKey = labelKey;
        }

        public String getKey() {
            return key;
        }

        public String getLabelKey() {
            return labelKey;
        }
    }

    private static final List<GuidanceType> SUPPORTED_TYPES = Arrays.asList(
            new GuidanceType("general", "guidance.type.general"),
            new GuidanceType("sextortion", "guidance.type.sextortion"),
            new GuidanceType("phishing", "guidance.type.phishing"),
            new GuidanceType("malware", "guidance.type.malware"),
            new GuidanceType("scam", "guidance.type.scam"),
            new GuidanceType("takeover", "guidance.type.takeover")
    );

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

    private String resolveGuidanceKey(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return "general";
        }
        String t = rawType.trim().toLowerCase();
        if (t.contains("sextortion") || t.contains("extortion") || t.contains("deepfake")) {
            return "sextortion";
        }
        if (t.contains("phishing") || t.contains("qr") || t.contains("link")) {
            return "phishing";
        }
        if (t.contains("malware") || t.contains("apk") || t.contains("file")) {
            return "malware";
        }
        if (t.contains("scam") || t.contains("commerce") || t.contains("investment") || t.contains("financial")) {
            return "scam";
        }
        if (t.contains("takeover") || t.contains("hack") || t.contains("impersonation")) {
            return "takeover";
        }
        return "general";
    }

    @GetMapping("/guidance")
    public String viewReportingGuidance(
            @RequestParam(name = "type", required = false) String type,
            HttpSession session,
            Model model
    ) {
        User currentUser = getLoggedInUser(session);
        if (currentUser == null) {
            return "redirect:/login";
        }

        String selectedKey = resolveGuidanceKey(type);

        model.addAttribute("supportedTypes", SUPPORTED_TYPES);
        model.addAttribute("selectedKey", selectedKey);
        model.addAttribute("isFallback",
                type != null && !type.isBlank()
                        && "general".equals(selectedKey)
                        && !"general".equalsIgnoreCase(type.trim()));
        return "guidance";
    }
}