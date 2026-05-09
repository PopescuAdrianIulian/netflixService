package com.netflix.contentservice.model;

//Tracks the video processing lifecycle
//flow
//pending->uploaded->encoding->ENCODED ->ready/failed


public enum VideoStatus {
    PENDING,
    UPLOADED,
    ENCODING,
    ENCODED,
    READY,
    FAILED
}
