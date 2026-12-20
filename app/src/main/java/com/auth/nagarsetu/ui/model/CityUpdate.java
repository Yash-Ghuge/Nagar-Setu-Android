package com.auth.nagarsetu.ui.model;

import androidx.annotation.NonNull;

/**
 * Represents a municipal department bulletin / city update stored in Cloud Firestore (`city_updates`).
 */
public class CityUpdate {

    private final String documentId;
    private final String title;
    private final String message;
    private final String department;
    private final String departmentId;
    private final String area;
    private final String priority;
    private final String createdByName;
    private final String imageUrl;
    private final String imageBase64;
    private final long createdAtMs;

    public CityUpdate(@NonNull String documentId,
                      @NonNull String title,
                      @NonNull String message,
                      @NonNull String department,
                      @NonNull String departmentId,
                      @NonNull String area,
                      @NonNull String priority,
                      @NonNull String createdByName,
                      @NonNull String imageUrl,
                      @NonNull String imageBase64,
                      long createdAtMs) {
        this.documentId = documentId;
        this.title = title;
        this.message = message;
        this.department = department;
        this.departmentId = departmentId;
        this.area = area;
        this.priority = priority;
        this.createdByName = createdByName;
        this.imageUrl = imageUrl;
        this.imageBase64 = imageBase64;
        this.createdAtMs = createdAtMs;
    }

    @NonNull
    public String getDocumentId() {
        return documentId;
    }

    @NonNull
    public String getTitle() {
        return title;
    }

    @NonNull
    public String getMessage() {
        return message;
    }

    @NonNull
    public String getDepartment() {
        return department;
    }

    @NonNull
    public String getDepartmentId() {
        return departmentId;
    }

    @NonNull
    public String getArea() {
        return area;
    }

    @NonNull
    public String getPriority() {
        return priority;
    }

    @NonNull
    public String getCreatedByName() {
        return createdByName;
    }

    @NonNull
    public String getImageUrl() {
        return imageUrl;
    }

    @NonNull
    public String getImageBase64() {
        return imageBase64;
    }

    public boolean hasImage() {
        return !imageBase64.isEmpty() || !imageUrl.isEmpty();
    }

    public long getCreatedAtMs() {
        return createdAtMs;
    }
}
