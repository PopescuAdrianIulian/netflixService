package com.netflix.streamingservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StreamingResponse {

    private String movieId;
    private String streamingUrl; //Presigned hls master playlist url
    private String quality;
    private long expiredInMinutes;

}
