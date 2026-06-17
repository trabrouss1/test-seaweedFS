package ci.trabrouss.testseaweedfs.domain.service;

import ci.trabrouss.testseaweedfs.domain.entity.Photo;
import ci.trabrouss.testseaweedfs.domain.entity.PhotoRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class StorageService {
	
	private final S3Client s3Client;
	@Value("${aws.s3.bucket-name}")
	private String bucketName;
	private final PhotoRepository photoRepository;
	
//	public StorageService(S3Client s3Client, @Value("${aws.s3.bucket-name}") String bucketName) {
//		this.s3Client = s3Client;
//		this.bucketName = bucketName;
//	}
	
	@PostConstruct
	public void initializeBucket() {
		try {
			s3Client.headBucket(HeadBucketRequest.builder().bucket(bucketName).build());
			log.info("Le bucket S3 '{}' existe déjà.", bucketName);
		} catch (S3Exception e) {
			// Si le code est 404 (Not Found) ou 403 (vérification refusée mais création possible)
			if (e.statusCode() == 404 || e.statusCode() == 403) {
				try {
					s3Client.createBucket(CreateBucketRequest.builder().bucket(bucketName).build());
					log.info("Bucket S3 '{}' créé avec succès au démarrage.", bucketName);
				} catch (Exception ex) {
					log.error("Impossible de créer le bucket au démarrage : {}", ex.getMessage());
				}
			} else {
				log.error("Erreur lors de la vérification du bucket S3 : {}", e.getMessage());
			}
		}
	}
	
	public String uploadBase64Image(String base64Content) {
		// 1. Nettoyer le préfixe data:image/... si présent (souvent envoyé par le frontend)
		String cleanBase64 = base64Content;
		String contentType = "image/jpeg"; // Type par défaut
		
		if (base64Content.contains(",")) {
			String[] parts = base64Content.split(",");
			String header = parts[0]; // ex: data:image/png;base64
			cleanBase64 = parts[1];
			
			// Extraction dynamique du Content-Type
			contentType = header.substring(header.indexOf(":") + 1, header.indexOf(";"));
		}
		
		// 2. Décoder la chaîne Base64 en bytes
		byte[] imageBytes = Base64.getDecoder().decode(cleanBase64);
		
		// 3. Générer un nom de fichier unique pour éviter les collisions
		String fileExtension = contentType.substring(contentType.indexOf("/") + 1);
		String fileName = UUID.randomUUID().toString() + "." + fileExtension;
		
		// 4. Préparer la requête S3
		PutObjectRequest putObjectRequest = PutObjectRequest.builder()
			.bucket(bucketName)
			.key(fileName)
			.contentType(contentType)
			.build();
		
		// 5. Envoyer le flux à SeaweedFS
		s3Client.putObject(putObjectRequest,
			RequestBody.fromInputStream(new ByteArrayInputStream(imageBytes), imageBytes.length));
		
		Photo photo = Photo.builder().fileName(fileName).build();
		photoRepository.save(photo);
		log.info("Photo uploaded: {}", photo);
		
		// Retourne le nom du fichier ou son URL relative pour le stocker dans ta base SQL
		return fileName;
	}
	
	
	public byte[] getPhoto(String fileName) {
		try {
			// 1. Préparer la requête pour cibler le fichier dans le bucket
			GetObjectRequest getObjectRequest = GetObjectRequest.builder()
				.bucket(bucketName)
				.key(fileName)
				.build();
			
			// 2. Récupérer le flux depuis SeaweedFS
			try (ResponseInputStream<GetObjectResponse> s3ObjectStream = s3Client.getObject(getObjectRequest)) {
				// 3. Lire tout le flux et le retourner sous forme de byte[]
				return s3ObjectStream.readAllBytes();
			}
		} catch (S3Exception e) {
			log.error("Erreur S3 lors de la récupération de la photo {}: {}", fileName, e.getMessage());
			throw new RuntimeException("Fichier introuvable sur le stockage distant");
		} catch (IOException e) {
			log.error("Erreur de lecture du flux pour la photo {}: {}", fileName, e.getMessage());
			throw new RuntimeException("Erreur lors de la lecture du fichier");
		}
	}
	
}
