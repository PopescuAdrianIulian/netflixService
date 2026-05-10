# Netflix Microservices - Copilot Instructions

## Architecture Overview

This is a **Netflix-like video streaming platform** built as a distributed microservices architecture. Services communicate primarily through **Kafka event topics** rather than direct service-to-service calls.

### Services

| Service | Purpose | Key Technologies |
|---------|---------|------------------|
| **video-service** | Video upload to S3 and Kafka event publishing | Spring Boot + AWS S3 + Kafka Producer |
| **encoding-service** | Consumes uploaded videos and encodes them | Spring Boot + Kafka Consumer |
| **content-service** | Movie metadata management and CRUD operations | Spring Boot + JPA/Hibernate + MySQL |
| **streaming-service** | Video streaming with URL caching | Spring Boot + Redis + Kafka Consumer |

### Infrastructure (docker-compose.yml)

- **MySQL** (3306) - Stores movie metadata
- **Redis** (6379) - Caches HLS streaming URLs
- **Kafka** (9092) + **Zookeeper** (2181) - Event streaming backbone
- All services connect via `netflix-network` bridge

### Event Flow

```
video-service (upload) 
  → publishes: "video.uploaded" 
  → encoding-service (listens, encodes)
    → publishes: "video.encoded"
      → content-service & streaming-service (listen)
```

## Build, Test, and Run

### Prerequisites
- Java 17
- Maven 3.8+
- Docker & Docker Compose

### Individual Service Commands

```bash
# Build a specific service
cd video-service && mvn clean package

# Build all services
mvn clean package -DskipTests

# Run all tests for a specific service
cd video-service && mvn test

# Run a specific test class
cd video-service && mvn test -Dtest=VideoServiceApplicationTests

# Run a single test method
cd video-service && mvn test -Dtest=VideoServiceApplicationTests#contextLoads

# Run tests across all services
mvn test

# Build with tests across all services
mvn clean package
```

### Start Infrastructure & Services

```bash
# Start all infrastructure and run services
docker-compose up -d

# View logs for all services
docker-compose logs -f

# View logs for specific service
docker-compose logs -f kafka
```

### Verify Services

After `docker-compose up -d`, verify services are running:

```bash
# Check running containers
docker-compose ps

# Check service health
curl http://localhost:8081/actuator/health    # content-service
curl http://localhost:8082/actuator/health    # video-service
curl http://localhost:8084/actuator/health    # streaming-service
```

### Example API Workflows

**1. Create a movie (content-service)**
```bash
curl -X POST http://localhost:8081/api/v1/movies \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Anime",
    "description": "A mind bending Animeee",
    "genre": "SCI_FI",
    "director": "YeshendraG",
    "cast": "Yeshendra",
    "releaseYear": 2023,
    "rating": 8.8,
    "thumbnailUrl": "test-movie-thumbnail-url.com",
    "durationMinutes": 148
  }'
```

Response:
```json
{
    "id": "18d8b27d-a71f-4c02-9b81-5dfd9ebb990a",
    "title": "Anime",
    "description": "A mind bending Animeee",
    "genre": "SCI_FI",
    "director": "YeshendraG",
    "cast": "Yeshendra",
    "releaseYear": 2023,
    "rating": 8.8,
    "thumbnailUrl": "test-movie-thumbnail-url.com",
    "durationMinutes": 148,
    "videoKey": null,
    "hlsUrl": null,
    "videoStatus": "PENDING",
    "createdAt": "2026-05-10T02:28:31.420076"
}
```

**2. Upload video (video-service)**
```bash
curl -X POST -F "file=@YOUR_VIDEO.mp4" \
  http://localhost:8082/api/v1/videos/upload/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a
```

Response:
```
Video uploaded successfully! Key: raw/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a/94380901-06bb-48b6-9d26-c4f3afec91c1_YOUR_VIDEO.mp4
Encoding started via Kafka
```

**3. Get movie after encoding (content-service)**
```bash
curl http://localhost:8081/api/v1/movies/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a
```

Response (after encoding completes):
```json
{
    "id": "18d8b27d-a71f-4c02-9b81-5dfd9ebb990a",
    "title": "Anime",
    "description": "A mind bending Animeee",
    "genre": "SCI_FI",
    "director": "YeshendraG",
    "cast": "Yeshendra",
    "releaseYear": 2023,
    "rating": 8.8,
    "thumbnailUrl": "test-movie-thumbnail-url.com",
    "durationMinutes": 148,
    "videoKey": "raw/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a/ed3f4840-7f2d-4d92-8f87-a72c5433963f_YOUR_VIDEO.mp4",
    "hlsUrl": "https://netflix-streaming-videos-...eu-north-1-an.s3.amazonaws.com/encoded/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a/master.m3u8",
    "videoStatus": "READY",
    "createdAt": "2026-05-10T02:25:36.342184"
}
```

**4. Get streaming URL (streaming-service)**
```bash
curl http://localhost:8084/api/v1/stream/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a
```

Response:
```json
{
    "movieId": "18d8b27d-a71f-4c02-9b81-5dfd9ebb990a",
    "streamingUrl": "https://netflix-streaming-videos-...s3.eu-north-1.amazonaws.com/encoded/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a/master.m3u8?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=...",
    "quality": "1080p,720p,480p,360p",
    "expiredInMinutes": 60
}
```

**5. List all movies (content-service)**
```bash
curl http://localhost:8081/api/v1/movies
```

**6. Filter by genre (content-service)**
```bash
curl http://localhost:8081/api/v1/movies/genre/SCI_FI
```

**7. Search by title (content-service)**
```bash
curl http://localhost:8081/api/v1/movies/search?title=Anime
```

## Key Conventions

### 1. Package Structure

All Java classes follow the pattern:
```
com.netflix.{service-name}
├── controller/        # REST endpoints
├── service/           # Business logic
├── model/             # JPA entities
├── dto/               # Data transfer objects
├── event/             # Kafka event classes
├── config/            # Spring @Configuration classes
└── repository/        # JPA repositories
```

### 2. Lombok Annotations

Services use **Lombok** extensively to reduce boilerplate:
- `@Data` - Generates getters, setters, equals, hashCode, toString
- `@RequiredArgsConstructor` - Generates constructor for `final` fields (dependency injection)
- `@Slf4j` - Provides `log` field for logging
- `@Builder` - Generates builder pattern for entities

Example:
```java
@Service
@Slf4j
@RequiredArgsConstructor
public class VideoService {
    private final S3Client s3Client;  // Auto-injected via constructor
    // log.info(...) available immediately
}
```

### 3. Kafka Events

Event classes are **DTOs that represent Kafka messages**:
- Located in `event/` package
- Must be serializable (use Lombok `@Data` for automatic serialization support)
- Used by both publisher and consumer services
- Named descriptively: `VideoUploadedEvent`, `VideoEncodedEvent`

**Producer Example** (video-service publishes `VideoUploadedEvent`):
```java
@Service
@Slf4j
@RequiredArgsConstructor
public class VideoService {
    private final KafkaTemplate<String, VideoUploadedEvent> kafkaTemplate;
    
    public void publishUploadEvent(String movieId, String s3Key) {
        VideoUploadedEvent event = VideoUploadedEvent.builder()
            .movieId(movieId)
            .s3Key(s3Key)
            .timestamp(LocalDateTime.now())
            .build();
        
        kafkaTemplate.send("video.uploaded", event);
        log.info("Published VideoUploadedEvent for movieId: {}", movieId);
    }
}
```

**Consumer Example** (encoding-service listens to `VideoUploadedEvent`):
```java
@Service
@Slf4j
@RequiredArgsConstructor
public class VideoEventConsumer {
    private final EncodingService encodingService;
    
    @KafkaListener(topics = "video.uploaded", groupId = "encoding-service-group")
    public void consumeVideoUploadedEvent(VideoUploadedEvent event) {
        log.info("Consumed VideoUploadedEvent for movieId: {}", event.getMovieId());
        try {
            encodingService.encodeVideo(event);
        } catch (Exception e) {
            log.error("Failed to process encoding for movieId: {} - {}", 
                event.getMovieId(), e.getMessage());
        }
    }
}
```

### 4. Configuration Classes

Spring `@Configuration` classes define beans (typically in `config/` package):
```java
@Configuration
public class KafkaConfig {
    @Bean
    public NewTopic videoUploadedTopic() {
        return TopicBuilder.name("video.uploaded")
            .partitions(3)
            .replicas(1)
            .build();
    }
}
```

### 5. REST Endpoints

Controllers use versioned API paths:
- Pattern: `/api/v1/{resource}`
- Example: `@RequestMapping("/api/v1/videos")`

### 6. Logging

Use SLF4J logger (via `@Slf4j` annotation):
```java
log.info("Video upload request for movie :{} file size :{}", movieId, fileSize);
log.error("Failed to process encoding for movie :{} - {}", movieId, error);
```

### 7. Database

**Content Service uses JPA/Hibernate:**
- Entities have UUID IDs: `@GeneratedValue(strategy = GenerationType.UUID)`
- Use `@CreationTimestamp` and `@UpdateTimestamp` for audit fields
- Enums stored as strings: `@Enumerated(EnumType.STRING)`

Example:
```java
@Entity
@Table(name = "movies")
public class Movie {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @CreationTimestamp
    private LocalDateTime createdAt;
}
```

### 8. AWS S3 Configuration

Services that interact with S3 (video-service, encoding-service) have `S3Config.java`:
- Configures AWS SDK client
- Location: `com.netflix.{service}.config.S3Config`

### 9. DTOs for API Responses

Content Service follows the DTO pattern for API responses:
- Request DTOs: `MovieRequest` 
- Response DTOs: `MovieResponse`
- Located in `dto/` package

### 10. Service Initialization

Entry point follows standard Spring Boot pattern:
```java
@SpringBootApplication
public class ServiceNameApplication {
    public static void main(String[] args) {
        SpringApplication.run(ServiceNameApplication.class, args);
    }
}
```

## Important Files Reference

- **Orchestration**: `docker-compose.yml` - Defines all infrastructure
- **Content DB Schema**: Managed by JPA/Hibernate (content-service)
- **Kafka Topics**: Defined in `video-service/src/main/java/.../config/KafkaConfig.java`
- **Service Ports** (per application.yaml in each service):
  - content-service: 8081 (`/api/v1/movies`)
  - video-service: 8082 (`/api/v1/videos/upload`)
  - streaming-service: 8084 (`/api/v1/stream`)
  - encoding-service: No external HTTP port (Kafka consumer only)
  - MySQL: 3306
  - Redis: 6379
  - Kafka: 9092
  - Zookeeper: 2181

## Development Workflow

1. **Add a feature to a service**: Modify code in `src/main/java`, then `mvn clean package`
2. **Add a Kafka topic**: Define `@Bean NewTopic` in service's `KafkaConfig`
3. **Add a JPA entity**: Create in `model/` package, add to `repository/`, run migrations
4. **Add an API endpoint**: Create method in `controller/`, add business logic in `service/`
5. **Test locally**: Run `docker-compose up -d`, then test with `curl` or client

## Notes

- Services auto-discover Kafka topics thanks to `KAFKA_AUTO_CREATE_TOPICS_ENABLE: "true"` in docker-compose
- MySQL root password: `root` (dev environment only)
- Services use Spring Boot 4.0.6 with Java 17
- No centralized config server; each service has its own configuration

## Spring Boot Configuration Patterns

All services use `application.yaml` with environment variable overrides:

```yaml
spring:
  application:
    name: service-name
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
    # Consumer config for listeners
    consumer:
      group-id: service-name-group
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      value-deserializer: org.springframework.kafka.support.serializer.JsonDeserializer
    # Producer config for KafkaTemplate
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.springframework.kafka.support.serializer.JsonSerializer

server:
  port: ${PORT:8081}

aws:
  access-key: ${AWS_ACCESS_KEY}
  secret-key: ${AWS_SECRET_KEY}
  region: ${AWS_REGION:eu-north-1}
  s3:
    bucket-name: ${AWS_BUCKET_NAME}
```

Override at runtime: `docker run -e DB_URL=jdbc:mysql://db:3306/content_db ...`

## Common Development Tasks

### Running a Full Integration Test Locally

1. Start infrastructure: `docker-compose up -d`
2. Wait 15 seconds for Kafka to initialize
3. Build all services: `mvn clean package -DskipTests`
4. Upload a video:
   ```bash
   curl -X POST -F "file=@sample.mp4" http://localhost:8082/api/v1/videos/upload/test-movie-1
   ```
5. Watch encoding-service process it:
   ```bash
   docker-compose logs -f encoding-service
   ```
6. Verify content-service received the event:
   ```bash
   curl http://localhost:8081/api/v1/movies
   ```

### Debugging Kafka Messages

```bash
# Connect to Kafka container and list topics
docker exec -it kafka kafka-topics --list --bootstrap-server localhost:9092

# Monitor a topic
docker exec -it kafka kafka-console-consumer --topic video.uploaded --bootstrap-server localhost:9092 --from-beginning

# Monitor with group tracking
docker exec -it kafka kafka-console-consumer --topic video.uploaded --bootstrap-server localhost:9092 --group debug-group
```

### Debugging Database Issues

```bash
# Connect to MySQL
docker exec -it mysql-netflix mysql -u root -proot -D content_db

# View all movies
SELECT * FROM movies;

# Check table structure
DESCRIBE movies;

# Monitor real-time queries
SHOW FULL PROCESSLIST;
```

## Troubleshooting

### Services Can't Connect to Kafka
- Ensure `docker-compose up -d` completed successfully
- Check `docker-compose logs kafka` for startup errors
- Wait 15 seconds for Kafka to fully initialize
- Verify bootstrap server config: should be `localhost:9092` for local dev

### MySQL Connection Errors
- Verify MySQL is running: `docker-compose ps`
- Check credentials in application.yaml match docker-compose.yml (root/root for dev)
- Ensure database `content_db` exists: verify in docker-compose env vars
- Test connection: `docker exec -it mysql-netflix mysql -u root -proot`

### Build Failures
- Ensure Java 17: `java -version`
- Clear Maven cache: `mvn clean -DskipTests`
- Check for compilation errors: `mvn compile`
- Verify Lombok is properly configured (check IDE annotation processor settings)

### Kafka Consumer Not Receiving Messages
- Verify topic exists: `docker exec -it kafka kafka-topics --list --bootstrap-server localhost:9092`
- Check consumer group: `docker exec -it kafka kafka-consumer-groups --list --bootstrap-server localhost:9092`
- Verify `@KafkaListener` method exists and service is running
- Ensure groupId matches in `@KafkaListener`

### Port Already in Use
- Find process using port: `lsof -i :8081` (macOS/Linux) or `netstat -ano | findstr :8081` (Windows)
- Kill process: `kill -9 <PID>` or change port in application.yaml
