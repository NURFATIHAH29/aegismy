package com.aegismy.javaweb;


import com.aegismy.User.User;
import com.aegismy.User.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Controller
public class AuthController {

    private final UserRepository userRepository;
    private final EmailService emailService;
    private final TotpService totpService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthController(UserRepository userRepository, EmailService emailService, TotpService totpService) {
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.totpService = totpService;
    }

    @GetMapping("/register")
    public String showRegister() {
        return "register";
    }

    @PostMapping("/register")
    public String register(
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam(defaultValue = "false") boolean ageConfirmed,
            Model model) {

        String cleanEmail = email == null ? "" : email.trim().toLowerCase();

        if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
            model.addAttribute("error", "Format e-mel tidak sah.");
            return "register";
        }
        if (password == null || password.length() < 8) {
            model.addAttribute("error", "Kata laluan mesti sekurang-kurangnya 8 aksara.");
            return "register";
        }
        if (!ageConfirmed) {
            model.addAttribute("error", "Anda mesti mengesahkan berumur 18 tahun ke atas.");
            return "register";
        }
        if (userRepository.existsByEmail(cleanEmail)) {
            model.addAttribute("error", "E-mel ini sudah didaftarkan.");
            return "register";
        }

        User user = new User(cleanEmail, passwordEncoder.encode(password), true);
        String token = UUID.randomUUID().toString();
        user.setVerificationToken(token);
        user.setVerificationExpiry(LocalDateTime.now().plusHours(24)); // Sah 24 jam (SRS)
        userRepository.save(user);

        boolean sent = emailService.sendVerificationEmail(cleanEmail, token);
        if (sent) {
            model.addAttribute("success", "Pendaftaran berjaya! Sila semak e-mel anda untuk mengesahkan akaun dalam masa 24 jam.");
        } else {
            model.addAttribute("success", "Akaun dicipta (tidak aktif). E-mel SMTP belum diset; sila semak pautan pengesahan di terminal Spring Boot.");
        }
        return "login";
    }

    @GetMapping("/verify")
    public String verifyAccount(@RequestParam String token, Model model) {
        Optional<User> userOpt = userRepository.findByVerificationToken(token);

        if (userOpt.isEmpty()) {
            model.addAttribute("error", "Pautan pengesahan tidak sah atau telah digunakan.");
            return "login";
        }

        User user = userOpt.get();
        if (user.getVerificationExpiry() == null || user.getVerificationExpiry().isBefore(LocalDateTime.now())) {
            model.addAttribute("error", "Pautan pengesahan telah tamat tempoh (lebih 24 jam). Akaun kekal tidak aktif.");
            return "login";
        }

        user.setVerified(true);
        user.setVerificationToken(null);
        user.setVerificationExpiry(null);
        userRepository.save(user);

        model.addAttribute("success", "Akaun berjaya disahkan! Anda kini boleh log masuk.");
        return "login";
    }

    @GetMapping("/login")
    public String showLogin() {
        return "login";
    }

    @PostMapping("/login")
    public String login(
            @RequestParam String email,
            @RequestParam String password,
            HttpSession session,
            Model model) {

        String cleanEmail = email == null ? "" : email.trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmail(cleanEmail);

        if (userOpt.isEmpty() || !passwordEncoder.matches(password, userOpt.get().getPasswordHash())) {
            model.addAttribute("error", "E-mel atau kata laluan tidak tepat.");
            return "login";
        }

        User user = userOpt.get();
        if (!user.isVerified()) {
            model.addAttribute("error", "Akaun belum disahkan. Sila klik pautan pengesahan yang dihantar ke e-mel anda.");
            return "login";
        }

        // Semak jika 2FA diaktifkan (UC-01 S2.2 / FR-AUTH-05)
        if (user.isTwoFactorEnabled() && user.getTwoFactorSecret() != null) {
            session.setAttribute("pendingUserId", user.getId());
            return "redirect:/login/2fa";
        }

        session.setAttribute("userId", user.getId());
        session.setAttribute("userEmail", user.getEmail());
        session.setAttribute("user", user);
        return "redirect:/";
    }

    @GetMapping("/login/2fa")
    public String showLogin2fa(HttpSession session) {
        if (session.getAttribute("pendingUserId") == null) {
            return "redirect:/login";
        }
        return "login-2fa";
    }

    @PostMapping("/login/2fa")
    public String verifyLogin2fa(@RequestParam String code, HttpSession session, Model model) {
        Long pendingUserId = (Long) session.getAttribute("pendingUserId");
        if (pendingUserId == null) {
            return "redirect:/login";
        }

        Optional<User> userOpt = userRepository.findById(pendingUserId);
        if (userOpt.isEmpty()) {
            session.removeAttribute("pendingUserId");
            return "redirect:/login";
        }

        User user = userOpt.get();
        String cleanCode = code == null ? "" : code.trim();
        if (!totpService.verifyCode(user.getTwoFactorSecret(), cleanCode)) {
            model.addAttribute("error", "Kod pengesahan 6-digit tidak sah. Sila cuba lagi.");
            return "login-2fa";
        }

        session.removeAttribute("pendingUserId");
        session.setAttribute("userId", user.getId());
        session.setAttribute("userEmail", user.getEmail());
        session.setAttribute("user", user);
        return "redirect:/";
    }

    @GetMapping("/account/2fa/setup")
    public String show2faSetup(HttpSession session, Model model) {
        Long userId = (Long) session.getAttribute("userId");
        if (userId == null) {
            return "redirect:/login";
        }

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            return "redirect:/login";
        }

        User user = userOpt.get();
        model.addAttribute("twoFactorEnabled", user.isTwoFactorEnabled());

        if (!user.isTwoFactorEnabled()) {
            String tempSecret = (String) session.getAttribute("temp2faSecret");
            if (tempSecret == null) {
                tempSecret = totpService.generateSecret();
                session.setAttribute("temp2faSecret", tempSecret);
            }
            model.addAttribute("secret", tempSecret);
            model.addAttribute("qrCodeUri", totpService.getQrCodeImageUri(tempSecret, user.getEmail()));
        }

        return "setup-2fa";
    }

    @PostMapping("/account/2fa/enable")
    public String enable2fa(@RequestParam String code, HttpSession session, Model model) {
        Long userId = (Long) session.getAttribute("userId");
        String tempSecret = (String) session.getAttribute("temp2faSecret");
        if (userId == null) {
            return "redirect:/login";
        }

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty() || tempSecret == null) {
            return "redirect:/account/2fa/setup";
        }

        User user = userOpt.get();
        String cleanCode = code == null ? "" : code.trim();
        if (!totpService.verifyCode(tempSecret, cleanCode)) {
            model.addAttribute("error", "Kod tidak sah. Sila pastikan masa peranti tepat dan cuba lagi.");
            model.addAttribute("twoFactorEnabled", false);
            model.addAttribute("secret", tempSecret);
            model.addAttribute("qrCodeUri", totpService.getQrCodeImageUri(tempSecret, user.getEmail()));
            return "setup-2fa";
        }

        user.setTwoFactorSecret(tempSecret);
        user.setTwoFactorEnabled(true);
        userRepository.save(user);

        session.removeAttribute("temp2faSecret");
        session.setAttribute("user", user);
        model.addAttribute("twoFactorEnabled", true);
        model.addAttribute("success", "Pengesahan Dua Faktor (2FA) berjaya diaktifkan!");
        return "setup-2fa";
    }

    @PostMapping("/account/2fa/disable")
    public String disable2fa(HttpSession session, Model model) {
        Long userId = (Long) session.getAttribute("userId");
        if (userId == null) {
            return "redirect:/login";
        }

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            user.setTwoFactorEnabled(false);
            user.setTwoFactorSecret(null);
            userRepository.save(user);
            session.setAttribute("user", user);
        }

        return "redirect:/account/2fa/setup";
    }

    @GetMapping("/forgot-password")
    public String showForgotPassword() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String processForgotPassword(@RequestParam String email, Model model) {
        String cleanEmail = email == null ? "" : email.trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmail(cleanEmail);

        if (userOpt.isPresent()) {
            User user = userOpt.get();
            String token = UUID.randomUUID().toString();
            user.setResetToken(token);
            user.setResetExpiry(LocalDateTime.now().plusHours(1));
            userRepository.save(user);
            emailService.sendPasswordResetEmail(cleanEmail, token);
        }

        // Mesej generik (elak user enumeration seperti dalam SSD UC-01)
        model.addAttribute("success", "Jika e-mel tersebut wujud dalam sistem, pautan set semula kata laluan telah dihantar.");
        return "forgot-password";
    }

    @GetMapping("/reset-password")
    public String showResetPassword(@RequestParam String token, Model model) {
        Optional<User> userOpt = userRepository.findByResetToken(token);
        if (userOpt.isEmpty() || userOpt.get().getResetExpiry() == null
                || userOpt.get().getResetExpiry().isBefore(LocalDateTime.now())) {
            model.addAttribute("error", "Pautan set semula kata laluan tidak sah atau telah tamat tempoh.");
            return "login";
        }
        model.addAttribute("token", token);
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String processResetPassword(
            @RequestParam String token,
            @RequestParam String password,
            Model model) {

        Optional<User> userOpt = userRepository.findByResetToken(token);
        if (userOpt.isEmpty() || userOpt.get().getResetExpiry() == null
                || userOpt.get().getResetExpiry().isBefore(LocalDateTime.now())) {
            model.addAttribute("error", "Pautan set semula kata laluan tidak sah atau telah tamat tempoh.");
            return "login";
        }

        if (password == null || password.length() < 8) {
            model.addAttribute("token", token);
            model.addAttribute("error", "Kata laluan baharu mesti sekurang-kurangnya 8 aksara.");
            return "reset-password";
        }

        User user = userOpt.get();
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setResetToken(null);
        user.setResetExpiry(null);
        userRepository.save(user);

        model.addAttribute("success", "Kata laluan berjaya dikemas kini! Sila log masuk dengan kata laluan baharu.");
        return "login";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }
}