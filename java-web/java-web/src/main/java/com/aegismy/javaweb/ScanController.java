package com.aegismy.javaweb;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Map;

@Controller
public class ScanController {

    private static final String PYTHON_URL_API = "http://127.0.0.1:5000/analyze-url";
    private static final String PYTHON_FILE_API = "http://127.0.0.1:5000/analyze-file";
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024; // 10 MB (FR-FIL-01)

    private final RestClient restClient = RestClient.create();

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
                    .uri(PYTHON_URL_API)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("url", url.trim()))
                    .retrieve()
                    .body(Map.class);

            model.addAttribute("urlResult", response);
        } catch (Exception e) {
            model.addAttribute("urlError", "Tidak dapat sambung ke servis Python ML. Pastikan app.py sedang berjalan di port 5000.");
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
            model.addAttribute("fileError", "Saiz fail melebihi had maksimum 10 MB.");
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
                    .uri(PYTHON_FILE_API)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            model.addAttribute("fileResult", response);
        } catch (Exception e) {
            model.addAttribute("fileError", "Gagal menganalisis fail. Pastikan app.py sedang berjalan di port 5000.");
        }

        return "index";
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxSizeException(MaxUploadSizeExceededException exc, Model model) {
        model.addAttribute("activeTab", "file");
        model.addAttribute("fileError", "Saiz fail melebihi had maksimum 10 MB. Sila pilih fail yang lebih kecil.");
        return "index";
    }
}