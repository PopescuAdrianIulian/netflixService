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

# Run tests for one service
cd video-service && mvn test

# Run a specific test class
cd video-service && mvn test -Dtest=VideoServiceApplicationTests

# Run a single test method
cd video-service && mvn test -Dtest=VideoServiceApplicationTests#testMethodName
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

# Test content-service API
curl http://localhost:8080/api/v1/movies

# Test video-service API (upload requires multipart form data)
curl -X POST -F "file=@video.mp4" http://localhost:8081/api/v1/videos/upload/movie123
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
- Must be serializable
- Used by both publisher and consumer services

Example consumer pattern:
```java
@KafkaListener(topics = "video.uploaded", groupId = "encoding-service-group")
public void consume(VideoUploadedEvent event) {
    // Process event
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
- **Kafka Topics**: Defined in `video-service/KafkaConfig.java`
- **Service Ports** (inferred from Spring Boot defaults and configs):
  - content-service: 8080
  - video-service: 8081
  - encoding-service: 8082
  - streaming-service: 8083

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
