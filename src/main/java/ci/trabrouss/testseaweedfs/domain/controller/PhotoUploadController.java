package ci.trabrouss.testseaweedfs.domain.controller;

import ci.trabrouss.testseaweedfs.domain.dto.UploadRequest;
import ci.trabrouss.testseaweedfs.domain.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLConnection;
import java.util.Map;

@RestController
@RequestMapping("/api/photos")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
@Slf4j
public class PhotoUploadController {
	
	private final StorageService storageService;
	
	@GetMapping("/test")
	public String hello() {
		log.info("Hello from the PhotoUploadController");
		return "Application OK";
	}
	
	@PostMapping("/upload")
	public ResponseEntity<Map<String, String>> uploadPhoto(@RequestBody UploadRequest request) {
		if (request.base64Image() == null || request.base64Image().isEmpty()) {
			return ResponseEntity.badRequest().body(Map.of("error", "Le contenu Base64 est vide"));
		}
		
		try {
			String fileName = storageService.uploadBase64Image(request.base64Image());
			return ResponseEntity.ok(Map.of(
				"message", "Image uploadée avec succès",
				"fileName", fileName
			));
		} catch (Exception e) {
			return ResponseEntity.internalServerError().body(Map.of("error", "Échec du stockage: " + e.getMessage()));
		}
	}
	
	@GetMapping("/{fileName:.+}")
	public ResponseEntity<byte[]> getPhoto(@PathVariable String fileName) {
		try {
			byte[] imageBytes = storageService.getPhoto(fileName);
			
			// Détecter dynamiquement le Content-Type (jpeg, png, etc.) basé sur l'extension du fichier
			String contentType = URLConnection.guessContentTypeFromName(fileName);
			if (contentType == null) {
				contentType = MediaType.IMAGE_JPEG_VALUE; // Valeur par défaut
			}
			
			return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(contentType))
				// Cache-Control optionnel pour booster les performances du front (évite de re-télécharger l'image à chaque refresh)
				.header(HttpHeaders.CACHE_CONTROL, "max-age=31536000")
				.body(imageBytes);
			
		} catch (RuntimeException e) {
			return ResponseEntity.notFound().build();
		}
	}
}
