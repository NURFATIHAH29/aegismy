package com.aegismy.javaweb;

import com.google.zxing.*;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.Optional;

@Service
public class QrDecoderService {

    public Optional<String> decodeUrlFromImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return Optional.empty();
        }
        try {
            BufferedImage image = ImageIO.read(file.getInputStream());
            if (image == null) {
                return Optional.empty(); // Not a valid image
            }
            LuminanceSource source = new BufferedImageLuminanceSource(image);
            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
            Result result = new MultiFormatReader().decode(bitmap);
            return Optional.ofNullable(result.getText());
        } catch (NotFoundException e) {
            return Optional.empty(); // No readable QR code found
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}