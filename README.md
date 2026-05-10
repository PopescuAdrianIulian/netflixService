# 🎬 Netflix Microservices Platform

A modern, event-driven microservices architecture for video streaming, built with Spring Boot, Kafka, and containerized infrastructure.

[![Java](https://img.shields.io/badge/Java-17-orange?logo=java)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.6-green?logo=springboot)](https://spring.io/projects/spring-boot)
[![Kafka](https://img.shields.io/badge/Kafka-7.4.0-black?logo=apache-kafka)](https://kafka.apache.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-blue?logo=docker)](https://www.docker.com/)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-blue?logo=mysql)](https://www.mysql.com/)

## 📑 Table of Contents

- [Overview](#overview)
- [Architecture](#architecture)
- [Technology Stack](#technology-stack)
- [Services](#services)
- [Prerequisites](#prerequisites)
- [Quick Start](#quick-start)
- [API Testing](#api-testing)
- [Project Structure](#project-structure)
- [Documentation](#documentation)

---

## Overview

This project simulates a Netflix-like video streaming platform where:

1. **Users upload videos** through the video-service
2. **Videos are encoded asynchronously** via Kafka event streaming
3. **Metadata is stored and indexed** in the content-service database
4. **HLS streams are generated and cached** for efficient playback
5. **Signed URLs are returned** to clients for secure streaming

The architecture emphasizes **loose coupling** through event-driven communication, allowing services to scale independently.

### Key Features

✅ **Event-Driven Architecture** - Services communicate via Kafka topics, not direct HTTP calls  
✅ **Video Processing Pipeline** - Automatic encoding triggered by upload events  
✅ **Metadata Management** - Full CRUD API for movie information  
✅ **Secure Streaming** - Signed AWS S3 URLs with automatic expiration  
✅ **Caching Layer** - Redis caching for HLS URLs  
✅ **Containerized** - Everything runs in Docker for consistency  
✅ **API Testing Ready** - Curl examples and Postman collection included

---

## Architecture

### Microservices Diagram

```mermaid
graph TB
    Client["👤 Client"]
    
    VS["📤 video-service<br/>(Port 8082)"]
    ES["⚙️ encoding-service"]
    CS["📋 content-service<br/>(Port 8081)"]
    SS["🎥 streaming-service<br/>(Port 8084)"]
    
    Kafka["📨 Kafka Event Bus"]
    Topic1["video.uploaded"]
    Topic2["video.encoded"]
    
    MySQL["🗄️ MySQL<br/>(content_db)"]
    Redis["💾 Redis<br/>(URL Cache)"]
    S3["☁️ AWS S3<br/>(Video Storage)"]
    
    Client -->|"Upload Video"| VS
    Client -->|"Get Movies"| CS
    Client -->|"Stream Video"| SS
    
    VS -->|"Save Raw Video"| S3
    VS -->|"Publish Event"| Topic1
    Topic1 -->|"Subscribe"| ES
    
    ES -->|"Encode Video"| S3
    ES -->|"Publish Event"| Topic2
    Topic2 -->|"Subscribe"| CS
    Topic2 -->|"Subscribe"| SS
    
    CS -->|"Read/Write"| MySQL
    SS -->|"Get HLS URL"| S3
    SS -->|"Cache & Expire"| Redis
    CS -->|"Update Status"| MySQL
    
    style VS fill:#4CAF50,color:#fff
    style ES fill:#FF9800,color:#fff
    style CS fill:#2196F3,color:#fff
    style SS fill:#9C27B0,color:#fff
    style Kafka fill:#000,color:#fff
    style MySQL fill:#00BCD4,color:#fff
    style Redis fill:#F44336,color:#fff
    style S3 fill:#FFC107,color:#000
```

### Event Flow

```
User uploads video to video-service
        ↓
Video saved to S3 (raw)
        ↓
"video.uploaded" event published to Kafka
        ↓
encoding-service consumes event
        ↓
Encodes video to HLS format
        ↓
"video.encoded" event published to Kafka
        ↓
content-service consumes → updates movie status to READY
streaming-service consumes → caches HLS URL in Redis
        ↓
Client fetches streaming URL from streaming-service
        ↓
Signed S3 URL returned with 1-hour expiration
```

---

## Technology Stack

### Core Services
- **Java 17** - Language
- **Spring Boot 4.0.6** - Framework
- **Maven 3.8+** - Build tool
- **Lombok** - Boilerplate reduction

### Message Queue & Events
- **Apache Kafka 7.4.0** - Event streaming
- **Zookeeper 2181** - Kafka coordination

### Databases & Cache
- **MySQL 8.0** - Movie metadata & status
- **Redis (latest)** - URL caching

### Cloud & Storage
- **AWS S3** - Video storage (raw + encoded)
- **AWS SDK for Java** - S3 client

### Containerization & Orchestration
- **Docker** - Containers
- **Docker Compose** - Orchestration

### API & Testing
- **Spring Web MVC** - REST endpoints
- **Spring Validation** - Input validation
- **Spring Actuator** - Health endpoints

---

## Services

### 📤 video-service (Port 8082)

**Responsibility**: Accept video uploads, store in S3, publish Kafka events

- **Endpoint**: `POST /api/v1/videos/upload/{movieId}`
- **Input**: Multipart file upload (up to 2GB)
- **Process**:
  1. Receives video file
  2. Uploads raw video to S3 with path: `s3://bucket/raw/{movieId}/{uuid}_{filename}.mp4`
  3. Publishes `VideoUploadedEvent` to Kafka topic `video.uploaded`
  4. Returns S3 key and confirmation
- **Tech**: Spring Boot + AWS S3 SDK + Kafka Producer

**Key Class**: `com.netflix.videoservice.service.VideoService`

---

### ⚙️ encoding-service

**Responsibility**: Listen for video uploads, encode to HLS, publish events

- **Trigger**: Kafka listener on `video.uploaded` topic, group: `encoding-service-group`
- **Process**:
  1. Consumes `VideoUploadedEvent`
  2. Downloads raw video from S3
  3. Encodes to HLS format (multiple bitrates: 1080p, 720p, 480p, 360p)
  4. Uploads encoded segments to S3 with path: `s3://bucket/encoded/{movieId}/{master.m3u8}`
  5. Publishes `VideoEncodedEvent` to Kafka topic `video.encoded`
- **Tech**: Spring Boot + AWS S3 SDK + Kafka Consumer
- **No External API** - Purely event-driven, no HTTP endpoints

**Key Class**: `com.netflix.encodingservice.service.VideoEventConsumer`

---

### 📋 content-service (Port 8081)

**Responsibility**: Manage movie metadata, listen for encoding events, provide CRUD API

- **Endpoints**:
  - `GET /api/v1/movies` - List all movies
  - `POST /api/v1/movies` - Create movie
  - `GET /api/v1/movies/{movieId}` - Get movie details
  - `GET /api/v1/movies/genre/{genre}` - Filter by genre (SCI_FI, ACTION, DRAMA, etc.)
  - `GET /api/v1/movies/search?title=...` - Search by title
- **Database**: MySQL (movies table with fields: id, title, description, genre, director, cast, releaseYear, rating, videoKey, hlsUrl, videoStatus, timestamps)
- **Kafka Listener**: Consumes `VideoEncodedEvent` from `video.encoded` topic
  - Updates movie status to `READY`
  - Stores HLS URL from encoding-service
- **Tech**: Spring Boot + JPA/Hibernate + MySQL + Kafka Consumer

**Key Classes**: 
- `com.netflix.contentservice.controller.ContentController`
- `com.netflix.contentservice.service.ContentService`
- `com.netflix.contentservice.model.Movie`

---

### 🎥 streaming-service (Port 8084)

**Responsibility**: Generate signed streaming URLs and cache them in Redis

- **Endpoint**: `GET /api/v1/stream/{movieId}`
- **Process**:
  1. Receives movie ID
  2. Checks Redis cache for HLS URL
  3. If cached: return immediately
  4. If not cached:
     - Get HLS URL from S3
     - Generate AWS Signature v4 signed URL (1-hour expiration)
     - Cache in Redis
     - Return streaming URL with quality info
- **Response**: Signed S3 URL + quality levels (1080p, 720p, 480p, 360p) + expiration time
- **Tech**: Spring Boot + Redis + AWS S3 SDK + Kafka Consumer (listens to `video.encoded` for cache updates)

**Key Class**: `com.netflix.streamingservice.service.StreamingService`

---

## Prerequisites

Before running, ensure you have:

- **Java 17** - [Download](https://www.oracle.com/java/technologies/downloads/)
  ```bash
  java -version  # Should show Java 17.x.x
  ```
- **Maven 3.8+** - [Download](https://maven.apache.org/download.cgi)
  ```bash
  mvn -version  # Should show Maven 3.8.x or higher
  ```
- **Docker & Docker Compose** - [Download](https://www.docker.com/products/docker-desktop)
  ```bash
  docker --version
  docker-compose --version
  ```
- **Git** - [Download](https://git-scm.com/)

---

## Quick Start

Get everything running in **~15 minutes**:

### Step 1: Clone the Repository

```bash
git clone https://github.com/PopescuAdrianIulian/netflixService.git
cd netflix
```

### Step 2: Start Infrastructure & Services

```bash
# Start all containers (MySQL, Redis, Kafka, Zookeeper, and all microservices)
docker-compose up -d

# Wait 15-20 seconds for Kafka to fully initialize
# Check status
docker-compose ps
```

Expected output:
```
CONTAINER ID   IMAGE                          STATUS
xxx            mysql:8.0                      Up (healthy)
xxx            redis:latest                   Up
xxx            cp-zookeeper:7.4.0            Up
xxx            cp-kafka:7.4.0                Up
```

### Step 3: Verify Services Are Running

```bash
# Check health endpoints
curl http://localhost:8081/actuator/health    # content-service
curl http://localhost:8082/actuator/health    # video-service
curl http://localhost:8084/actuator/health    # streaming-service

# Should return: {"status":"UP"}
```

**✅ All set! Services are running.**

### Step 4: Test with Sample API Calls

See [API Testing](#api-testing) section below for complete examples.

---

## API Testing

### End-to-End Workflow

Below are real, tested API examples showing the complete video streaming pipeline.

#### 1️⃣ Create a Movie Entry

```bash
curl -X POST http://localhost:8081/api/v1/movies \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Inception",
    "description": "A mind-bending sci-fi thriller",
    "genre": "SCI_FI",
    "director": "Christopher Nolan",
    "cast": "Leonardo DiCaprio, Marion Cotillard",
    "releaseYear": 2010,
    "rating": 8.8,
    "thumbnailUrl": "https://example.com/inception.jpg",
    "durationMinutes": 148
  }'
```

**Response:**
```json
{
    "id": "movieId",
    "title": "Inception",
    "description": "A mind-bending sci-fi thriller",
    "genre": "SCI_FI",
    "director": "Christopher Nolan",
    "cast": "Leonardo DiCaprio, Marion Cotillard",
    "releaseYear": 2010,
    "rating": 8.8,
    "thumbnailUrl": "https://example.com/inception.jpg",
    "durationMinutes": 148,
    "videoKey": null,
    "hlsUrl": null,
    "videoStatus": "PENDING",
    "createdAt": "2026-05-10T02:28:31.420076"
}
```

**💾 Save the `id` from the response - you'll need it for uploading the video.**

---

#### 2️⃣ Upload Video

```bash


curl -X POST \
  -F "file=@/path/to/your/video.mp4" \
  http://localhost:8082/api/v1/videos/upload/movieId
```

**Response:**
```
Video uploaded successfully! Key: raw/...
Encoding started via Kafka
```

⏳ **Wait 30-60 seconds** for encoding to complete (depends on video size).

---

#### 3️⃣ Check Movie Status (After Encoding)

```bash
curl http://localhost:8081/api/v1/movies/movieId
```

**Response (videoStatus changed to READY):**
```json
{
  "id": "movieId",
  "title": "Inception",
  "videoKey": "raw/18d8b27d-a71f-4c02-9b81-5dfd9ebb990a/94380901-06bb-48b6-9d26-c4f3afec91c1_video.mp4",
  "hlsUrl": "...",
  "videoStatus": "READY",
  "createdAt": "2026-05-10T02:25:36.342184"
}
```

---

#### 4️⃣ Get Signed Streaming URL

```bash
curl http://localhost:8084/api/v1/stream/movieId
```

**Response:**
```json
{
    "movieId": "movieId",
    "streamingUrl": "....",
    "quality": "1080p,720p,480p,360p",
    "expiredInMinutes": 60
}
```

💡 **This URL is signed and will expire in 60 minutes.**

---

#### 5️⃣ List All Movies

```bash
curl http://localhost:8081/api/v1/movies
```

---

#### 6️⃣ Filter by Genre

```bash
curl http://localhost:8081/api/v1/movies/genre/SCI_FI
```

---

#### 7️⃣ Search by Title

```bash
curl http://localhost:8081/api/v1/movies/search?title=Inception
```

---

### Postman Collection

For easier API testing with pre-configured requests, use the Postman collection:

📦 **File**: `.github/Netflix_API.postman_collection.json`

**Import Instructions**:
1. Open Postman
2. Click **Import** → Select file → `.github/Netflix_API.postman_collection.json`
3. Environment variables are auto-configured for localhost
4. All requests are organized by service
5. Test data is pre-populated

**Features**:
- ✅ Pre-configured base URLs
- ✅ Pre-populated request bodies with realistic data
- ✅ Environment variables for movie IDs
- ✅ Organized into folders by service

---

### Service Ports & Endpoints Reference

| Service | Port | Base URL | Key Endpoints |
|---------|------|----------|----------------|
| **content-service** | 8081 | `http://localhost:8081` | `GET/POST /api/v1/movies`, `/api/v1/movies/{id}`, `/api/v1/movies/genre/{genre}`, `/api/v1/movies/search?title=...` |
| **video-service** | 8082 | `http://localhost:8082` | `POST /api/v1/videos/upload/{movieId}` |
| **streaming-service** | 8084 | `http://localhost:8084` | `GET /api/v1/stream/{movieId}` |
| **encoding-service** | — | — | No HTTP endpoints (Kafka consumer only) |

---

## Project Structure

```
netflix/
├── README.md                          # This file
├── docker-compose.yml                 # Infrastructure & services orchestration
├── .github/
│   ├── copilot-instructions.md        # Detailed Copilot instructions for developers
│   └── Netflix_API.postman_collection.json  # Postman collection for API testing
│
├── video-service/
│   ├── pom.xml                        # Maven dependencies
│   ├── src/main/java/.../
│   │   ├── VideoServiceApplication    # Spring Boot entry point
│   │   ├── controller/                # REST endpoints
│   │   ├── service/                   # Business logic (S3 upload, Kafka publish)
│   │   ├── event/                     # VideoUploadedEvent DTO
│   │   └── config/                    # S3Config, KafkaConfig
│   └── src/test/java/
│
├── encoding-service/
│   ├── pom.xml
│   ├── src/main/java/.../
│   │   ├── EncodingServiceApplication
│   │   ├── service/                   # VideoEventConsumer, EncodingService
│   │   ├── event/                     # Event DTOs
│   │   └── config/                    # S3Config
│   └── src/test/java/
│
├── content-service/
│   ├── pom.xml
│   ├── src/main/java/.../
│   │   ├── ContentServiceApplication
│   │   ├── controller/                # ContentController (REST API)
│   │   ├── service/                   # ContentService (business logic)
│   │   ├── model/                     # Movie entity, Genre enum, VideoStatus enum
│   │   ├── dto/                       # MovieRequest, MovieResponse
│   │   ├── repository/                # MovieRepository (JPA)
│   │   └── config/                    # KafkaConfig
│   └── src/test/java/
│
└── streaming-service/
    ├── pom.xml
    ├── src/main/java/.../
    │   ├── StreamingServiceApplication
    │   ├── controller/                # REST endpoints
    │   ├── service/                   # StreamingService (Redis + S3)
    │   └── config/                    # RedisConfig, S3Config
    └── src/test/java/
```

---

## Documentation

### 📖 For Developers

For deeper technical details, conventions, and advanced usage:

👉 **See `.github/copilot-instructions.md`** for:
- Build, test, and lint commands
- Detailed package structure and conventions
- Lombok annotation patterns
- Kafka event producer/consumer patterns
- JPA entity patterns
- Spring Boot configuration patterns
- Spring configuration patterns
- AWS S3 integration details
- Development workflow
- Debugging guides
- Troubleshooting steps
- Common development tasks

### 🏗️ Architecture Details

The event-driven architecture ensures:
- **Loose Coupling**: Services don't call each other directly
- **Scalability**: Encoding-service can scale to multiple instances
- **Resilience**: If one service is down, events queue in Kafka
- **Auditability**: All operations are logged as events

### 🔧 Troubleshooting

**Services won't start?**
```bash
# Check logs
docker-compose logs -f

# Restart all services
docker-compose restart

# Full reset
docker-compose down -v
docker-compose up -d
```

**Kafka not working?**
```bash
# Check Kafka container
docker-compose logs -f kafka

# Wait longer - Kafka takes 10-15 seconds to initialize
sleep 20
curl http://localhost:8081/actuator/health
```

**MySQL connection error?**
```bash
# Verify credentials in application.yaml
# Default: root/root

docker exec -it mysql-netflix mysql -u root -proot -D content_db
SHOW TABLES;
```

For more troubleshooting steps, see `.github/copilot-instructions.md`.

---

## Contributing

1. Follow the conventions outlined in `.github/copilot-instructions.md`
2. Test locally with `docker-compose up -d` and the provided curl examples
3. Ensure all tests pass: `mvn test`
4. Commit with descriptive messages

---

## License

This project is part of the Netflix Microservices learning platform.

---

## Quick Reference

| Task | Command |
|------|---------|
| Start everything | `docker-compose up -d` |
| Stop everything | `docker-compose down` |
| View logs | `docker-compose logs -f [service]` |
| Build all services | `mvn clean package -DskipTests` |
| Run tests | `mvn test` |
| Check health | `curl http://localhost:8081/actuator/health` |
| List movies | `curl http://localhost:8081/api/v1/movies` |

---

**🚀 Ready to stream? Start with the Quick Start section above!**
