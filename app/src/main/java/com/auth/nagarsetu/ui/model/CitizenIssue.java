package com.auth.nagarsetu.ui.model;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represents a citizen-reported civic issue stored in Cloud Firestore,
 * including optional authority tracking metadata and additional photos.
 */
public class CitizenIssue {

    private final String documentId;
    private final String complaintId;
    private final String category;
    private final String description;
    private final String mediaUrl;
    private final String mediaBase64;
    private final String mediaType;
    private final double latitude;
    private final double longitude;
    private final String address;
    private final String status;
    private final long createdAtMs;

    private final String userId;
    private final String reporterLabel;
    private final long updatedAtMs;
    private final String department;
    private final String trackingNote;
    private final String deadline;
    private final List<String> mediaUrls;
    private final List<String> mediaBase64List;

    public CitizenIssue(@NonNull String documentId,
                        @NonNull String complaintId,
                        @NonNull String category,
                        @NonNull String description,
                        @NonNull String mediaUrl,
                        @NonNull String mediaBase64,
                        @NonNull String mediaType,
                        double latitude,
                        double longitude,
                        @NonNull String address,
                        @NonNull String status,
                        long createdAtMs) {
        this(
                documentId,
                complaintId,
                category,
                description,
                mediaUrl,
                mediaBase64,
                mediaType,
                latitude,
                longitude,
                address,
                status,
                createdAtMs,
                "",
                "Citizen",
                createdAtMs,
                "",
                "",
                "",
                Collections.emptyList(),
                Collections.emptyList()
        );
    }

    public CitizenIssue(@NonNull String documentId,
                        @NonNull String complaintId,
                        @NonNull String category,
                        @NonNull String description,
                        @NonNull String mediaUrl,
                        @NonNull String mediaBase64,
                        @NonNull String mediaType,
                        double latitude,
                        double longitude,
                        @NonNull String address,
                        @NonNull String status,
                        long createdAtMs,
                        @NonNull String userId,
                        @NonNull String reporterLabel,
                        long updatedAtMs,
                        @NonNull String department,
                        @NonNull String trackingNote,
                        @NonNull String deadline) {
        this(
                documentId,
                complaintId,
                category,
                description,
                mediaUrl,
                mediaBase64,
                mediaType,
                latitude,
                longitude,
                address,
                status,
                createdAtMs,
                userId,
                reporterLabel,
                updatedAtMs,
                department,
                trackingNote,
                deadline,
                Collections.emptyList(),
                Collections.emptyList()
        );
    }

    public CitizenIssue(@NonNull String documentId,
                        @NonNull String complaintId,
                        @NonNull String category,
                        @NonNull String description,
                        @NonNull String mediaUrl,
                        @NonNull String mediaBase64,
                        @NonNull String mediaType,
                        double latitude,
                        double longitude,
                        @NonNull String address,
                        @NonNull String status,
                        long createdAtMs,
                        @NonNull String userId,
                        @NonNull String reporterLabel,
                        long updatedAtMs,
                        @NonNull String department,
                        @NonNull String trackingNote,
                        @NonNull String deadline,
                        @NonNull List<String> mediaUrls,
                        @NonNull List<String> mediaBase64List) {
        this.documentId = documentId;
        this.complaintId = complaintId;
        this.category = category;
        this.description = description;
        this.mediaUrl = mediaUrl;
        this.mediaBase64 = mediaBase64;
        this.mediaType = mediaType;
        this.latitude = latitude;
        this.longitude = longitude;
        this.address = address;
        this.status = status;
        this.createdAtMs = createdAtMs;
        this.userId = userId;
        this.reporterLabel = reporterLabel;
        this.updatedAtMs = updatedAtMs;
        this.department = department;
        this.trackingNote = trackingNote;
        this.deadline = deadline;
        this.mediaUrls = Collections.unmodifiableList(new ArrayList<>(mediaUrls));
        this.mediaBase64List = Collections.unmodifiableList(new ArrayList<>(mediaBase64List));
    }

    @NonNull
    public String getDocumentId() {
        return documentId;
    }

    @NonNull
    public String getComplaintId() {
        return complaintId;
    }

    @NonNull
    public String getCategory() {
        return category;
    }

    @NonNull
    public String getDescription() {
        return description;
    }

    @NonNull
    public String getMediaUrl() {
        return mediaUrl;
    }

    @NonNull
    public String getMediaBase64() {
        return mediaBase64;
    }

    @NonNull
    public String getMediaType() {
        return mediaType;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    @NonNull
    public String getAddress() {
        return address;
    }

    @NonNull
    public String getStatus() {
        return status;
    }

    public long getCreatedAtMs() {
        return createdAtMs;
    }

    @NonNull
    public String getUserId() {
        return userId;
    }

    @NonNull
    public String getReporterLabel() {
        return reporterLabel;
    }

    public long getUpdatedAtMs() {
        return updatedAtMs;
    }

    @NonNull
    public String getDepartment() {
        return department;
    }

    @NonNull
    public String getTrackingNote() {
        return trackingNote;
    }

    @NonNull
    public String getDeadline() {
        return deadline;
    }

    @NonNull
    public List<String> getMediaUrls() {
        return mediaUrls;
    }

    @NonNull
    public List<String> getMediaBase64List() {
        return mediaBase64List;
    }
}
