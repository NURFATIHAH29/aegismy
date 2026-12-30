package com.aegismy.javaweb;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.Optional;

@Controller
public class ScanController {

    private static final long MAX_FILE_SIZE = 30L * 1024 * 1024; // 30 MB (FR-FIL-01)

    private final String pythonUrlApi;
    private final String pythonFileApi;
    private final RestClient restClient = RestClient.create();
    private final QrDecoderService qrDecoderService;

    public ScanController(
            QrDecoderService qrDecoderService,
            @Value("${ml.service.url:https://aegismy-1.onrender.com}") String mlServiceUrl) {
        this.qrDecoderService = qrDecoderService;
        String baseUrl = mlServiceUrl.trim().replaceAll("/+$", "");
        this.pythonUrlApi = baseUrl + "/analyze-url";
        this.pythonFileApi = baseUrl + "/analyze-file";
    }

    @PostMapping("/scan-scam")
    public String scanScam(
            @RequestParam(defaultValue = "ecommerce") String category,
            @RequestParam(required = false) Double rrp,
            @RequestParam(required = false) Double offerPrice,
            // E-Commerce (Laluan A)
            @RequestParam(defaultValue = "false") boolean ecLowPrice,
            @RequestParam(defaultValue = "false") boolean ecOffPlatform,
            @RequestParam(defaultValue = "false") boolean ecUrgency,
            @RequestParam(defaultValue = "false") boolean ecExcuse,
            @RequestParam(defaultValue = "false") boolean ecNoVideoCall,
            @RequestParam(defaultValue = "false") boolean ecNotCheckedMule,
            // Pelaburan / Kewangan (Laluan B)
            @RequestParam(defaultValue = "false") boolean invHighReturn,
            @RequestParam(defaultValue = "false") boolean invPersonalAccount,
            @RequestParam(defaultValue = "false") boolean invUrgency,
            @RequestParam(defaultValue = "false") boolean invAskOtp,
            @RequestParam(defaultValue = "false") boolean invRandomContact,
            @RequestParam(defaultValue = "false") boolean invUpfrontFee,
            Model model) {

        double score = 0.0;
        java.util.List<String> indicators = new java.util.ArrayList<>();
        String discountBadge = null;
        String discountPercentText = null;

        if ("ecommerce".equals(category)) {
            // Kalkulator Realiti Harga
            if (rrp != null && offerPrice != null && rrp > 0 && offerPrice >= 0) {
                double discount = ((rrp - offerPrice) / rrp) * 100.0;
                discountPercentText = String.format("%.1f%%", discount);
                if (discount > 35.0) {
                    score += 0.30;
                    discountBadge = "HIGH";
                    indicators.add("Anomali Harga: Diskaun " + discountPercentText + " (>35%) — jarang berlaku untuk barangan baharu tulen.");
                } else if (discount >= 15.0) {
                    score += 0.15;
                    discountBadge = "MEDIUM";
                    indicators.add("Diskaun Agak Tinggi (" + discountPercentText + "): Pastikan bukan set clone, refurbished, atau tanpa waranti.");
                } else {
                    discountBadge = "LOW";
                }
            } else if (ecLowPrice) {
                score += 0.30;
                indicators.add("Harga tawaran jauh lebih murah (>30%–40% diskaun) berbanding harga pasaran rasmi.");
            }

            if (ecOffPlatform) {
                score += 0.30;
                indicators.add("Urus niaga dialihkan ke WhatsApp/Telegram & diminta pindahan ke akaun bank peribadi (tiada perlindungan escrow).");
            }
            if (ecUrgency) {
                score += 0.15;
                indicators.add("Penjual mendesak bayaran deposit segera (taktik tekanan masa).");
            }
            if (ecExcuse) {
                score += 0.20;
                indicators.add("Menggunakan alasan harga murah yang mencurigakan (lelong kastam / hadiah / kedai tutup).");
            }
            if (ecNoVideoCall) {
                score += 0.10;
                indicators.add("Penjual menolak panggilan video pengesahan fizikal atau menutup ruangan komen media sosial.");
            }
            if (ecNotCheckedMule) {
                score += 0.15;
                indicators.add("Akaun bank atau nombor telefon penjual belum disemak atau mempunyai rekod di Semak Mule PDRM.");
            }
        } else {
            // Laluan B: Pelaburan / Kewangan
            if (invHighReturn) {
                score += 0.30;
                indicators.add("Janji pulangan tinggi atau tetap dalam masa singkat (ciri biasa skim pelaburan palsu).");
            }
            if (invPersonalAccount) {
                score += 0.30;
                indicators.add("Diminta memindahkan wang ke akaun bank peribadi (risiko akaun keldai / mule account).");
            }
            if (invUrgency) {
                score += 0.15;
                indicators.add("Terdapat tekanan masa atau diminta merahsiakan transaksi daripada pihak lain.");
            }
            if (invAskOtp) {
                score += 0.35;
                indicators.add("Diminta berkongsi OTP, TAC, PIN, atau maklumat log masuk perbankan.");
            }
            if (invRandomContact) {
                score += 0.10;
                indicators.add("Dihubungi secara rawak melalui WhatsApp, Telegram, atau SMS tanpa saluran rasmi.");
            }
            if (invUpfrontFee) {
                score += 0.25;
                indicators.add("Memerlukan bayaran pendahuluan (deposit/yuran) sebelum menerima pulangan atau pinjaman.");
            }
        }

        if (score > 1.0) score = 1.0;

        String riskLevel = (score >= 0.60) ? "HIGH" : (score >= 0.25 ? "MEDIUM" : "LOW");
        if (indicators.isEmpty()) {
            indicators.add("Tiada indikator penipuan utama yang dikesan berdasarkan jawapan anda.");
        }

        model.addAttribute("activeTab", "scam");
        model.addAttribute("scamCategory", category);
        model.addAttribute("scamRiskLevel", riskLevel);
        model.addAttribute("scamRiskScore", String.format("%.2f", score));
        model.addAttribute("scamIndicators", indicators);
        model.addAttribute("discountPercent", discountPercentText);
        model.addAttribute("discountBadge", discountBadge);
        return "index";
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("activeTab", "url");
        return "index";
    }

    @PostMapping("/scan")
    public String scanUrl(@RequestParam("url") String url, Model model) {
        model.addAttribute("activeTab", "url");
        model.addAttribute("submittedUrl", url);

        if (url == null || url.trim().isEmpty()) {
            model.addAttribute("urlError", "URL tidak boleh kosong. Sila masukkan pautan yang sah.");
            return "index";
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restClient.post()
                    .uri(pythonUrlApi)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("url", url.trim()))
                    .retrieve()
                    .body(Map.class);

            model.addAttribute("urlResult", response);
        } catch (Exception e) {
            model.addAttribute("urlError", "Tidak dapat sambung ke servis Python ML (" + pythonUrlApi + ").");
        }

        return "index";
    }

    @PostMapping("/scan-qr")
    public String scanQrCode(@RequestParam("qrImage") MultipartFile qrImage, Model model) {
        model.addAttribute("activeTab", "url");

        Optional<String> extractedOpt = qrDecoderService.decodeUrlFromImage(qrImage);
        if (extractedOpt.isEmpty()) {
            model.addAttribute("urlError", "Tiada kod QR / URL yang boleh dibaca dalam imej yang dimuat naik.");
            return "index";
        }

        String extractedUrl = extractedOpt.get().trim();
        model.addAttribute("extractedUrl", extractedUrl);
        model.addAttribute("submittedUrl", extractedUrl);

        if (!extractedUrl.startsWith("http://") && !extractedUrl.startsWith("https://")) {
            model.addAttribute("urlError", "Kandungan QR bukan URL HTTP/HTTPS yang sah.");
            return "index";
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restClient.post()
                    .uri(pythonUrlApi)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("url", extractedUrl))
                    .retrieve()
                    .body(Map.class);

            model.addAttribute("urlResult", response);
        } catch (Exception e) {
            model.addAttribute("urlError", "URL berjaya diekstrak daripada QR, tetapi gagal sambung ke servis Python ML (" + pythonUrlApi + ").");
        }

        return "index";
    }

    @PostMapping("/scan-file")
    public String scanFile(@RequestParam("file") MultipartFile file, Model model) {
        model.addAttribute("activeTab", "file");

        if (file == null || file.isEmpty()) {
            model.addAttribute("fileError", "Tiada fail dipilih. Sila muat naik fail untuk dianalisis.");
            return "index";
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            model.addAttribute("fileError", "Saiz fail melebihi had maksimum 30 MB.");
            return "index";
        }

        try {
            byte[] fileBytes = file.getBytes();
            String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "uploaded_file";

            ByteArrayResource fileResource = new ByteArrayResource(fileBytes) {
                @Override
                public String getFilename() {
                    return filename;
                }
            };

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", fileResource);

            @SuppressWarnings("unchecked")
            Map<String, Object> response = restClient.post()
                    .uri(pythonFileApi)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            model.addAttribute("fileResult", response);
        } catch (Exception e) {
            model.addAttribute("fileError", "Gagal menganalisis fail melalui servis Python ML (" + pythonFileApi + ").");
        }

        return "index";
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxSizeException(MaxUploadSizeExceededException exc, Model model) {
        model.addAttribute("activeTab", "file");
        model.addAttribute("fileError", "Saiz fail melebihi had maksimum 30 MB. Sila pilih fail yang lebih kecil.");
        return "index";
    }
}