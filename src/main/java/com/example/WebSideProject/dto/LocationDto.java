package com.example.WebSideProject.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.extern.jackson.Jacksonized;

public class LocationDto {

    @Getter
    @Builder(toBuilder = true)
    @Jacksonized
    public static class Response {
        private String locationName;
        private String regionName;
        private String kind;
        private boolean localFallback;
        private boolean partial;
        private double latitude;
        private double longitude;
        private int nx;
        private int ny;

        /** Stable only for matching a displayed choice against a fresh search (never an authorization token). */
        public java.util.UUID getChoiceId() {
            String key = locationName + "\n" + regionName + "\n" + kind + "\n" + latitude + "," + longitude;
            return java.util.UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
