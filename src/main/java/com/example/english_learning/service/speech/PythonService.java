package com.example.english_learning.service.speech;

import com.example.english_learning.dto.request.TranslateRequest;
import com.example.english_learning.service.other.AIService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@Service
public class PythonService {

    @Value("${python.service.url:}")
    private String pythonUrl;

    @Value("${groq.api.key:}")
    private String groqApiKey;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private AIService aiService;

    public Map<String, Object> translateText(TranslateRequest request) {
        try {
            return aiService.translate(
                    request.getText(),
                    request.getSource_lang(),
                    request.getTarget_lang()
            );
        } catch (Exception e) {
            e.printStackTrace();
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Dịch thất bại: " + e.getMessage()
            );
        }
    }

    public Map<String, Object> scoreAudio(MultipartFile file) {
        File tempFile = null;

        try {
            Path tempDir = Files.createTempDirectory("upload_audio_temp");
            String origName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "recording.webm";
            tempFile = tempDir.resolve(origName).toFile();
            file.transferTo(tempFile);

            // 1. Thử gọi Modal Python server trước nếu có cấu hình PYTHON_SERVICE_URL
            if (pythonUrl != null && !pythonUrl.isBlank()) {
                try {
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.MULTIPART_FORM_DATA);

                    MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
                    body.add("file", new FileSystemResource(tempFile));

                    HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(body, headers);
                    ResponseEntity<Map> response = restTemplate.postForEntity(pythonUrl.trim() + "/transcribe", requestEntity, Map.class);
                    if (response.getBody() != null) {
                        return response.getBody();
                    }
                } catch (Exception modalErr) {
                    System.err.println("Modal /transcribe unavailable, falling back to Groq Whisper: " + modalErr.getMessage());
                }
            }

            // 2. Fallback sang Groq Whisper (whisper-large-v3-turbo)
            return transcribeWithGroqWhisper(tempFile);

        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Xử lý file không thành công");
        } catch (Exception e) {
            e.printStackTrace();
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chức năng hiện không thể sử dụng. Vui lòng thử lại sau");
        } finally {
            if (tempFile != null && tempFile.exists()) {
                boolean deleted = tempFile.delete();
                if (!deleted) System.err.println("Không thể xóa file tạm: " + tempFile.getAbsolutePath());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> transcribeWithGroqWhisper(File audioFile) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("Authorization", "Bearer " + groqApiKey);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new FileSystemResource(audioFile));
        body.add("model", "whisper-large-v3-turbo");
        body.add("language", "en");
        body.add("response_format", "verbose_json");
        body.add("timestamp_granularities[]", "word");
        body.add("timestamp_granularities[]", "segment");

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "https://api.groq.com/openai/v1/audio/transcriptions",
                new HttpEntity<>(body, headers),
                Map.class
        );

        Map<String, Object> resp = response.getBody();
        if (resp == null) {
            throw new RuntimeException("Empty response from Groq Whisper");
        }

        List<Map<String, Object>> segments = (List<Map<String, Object>>) resp.getOrDefault("segments", List.of());
        List<Map<String, Object>> words = (List<Map<String, Object>>) resp.getOrDefault("words", List.of());

        // Tính confidence trung bình từ avg_logprob của segments nếu word chưa có score
        double avgProb = 0.85;
        if (!segments.isEmpty()) {
            double sum = 0;
            int cnt = 0;
            for (Map<String, Object> seg : segments) {
                Object lp = seg.get("avg_logprob");
                if (lp instanceof Number n) {
                    sum += Math.min(1.0, Math.max(0.3, Math.exp(n.doubleValue())));
                    cnt++;
                }
            }
            if (cnt > 0) avgProb = sum / cnt;
        }

        List<Map<String, Object>> wordSegments = new ArrayList<>();
        for (Map<String, Object> w : words) {
            Map<String, Object> item = new HashMap<>(w);
            item.putIfAbsent("score", avgProb);
            wordSegments.add(item);
        }

        Map<String, Object> normalized = new HashMap<>();
        normalized.put("text", resp.getOrDefault("text", ""));
        normalized.put("segments", segments);
        normalized.put("word_segments", wordSegments);
        return normalized;
    }
}
