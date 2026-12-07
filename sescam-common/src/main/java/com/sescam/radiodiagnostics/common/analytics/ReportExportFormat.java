package com.sescam.radiodiagnostics.common.analytics;

/** Supported export formats for operational reports (UC-AAD-06). */
public enum ReportExportFormat {
    CSV("text/csv;charset=UTF-8", "csv"),
    JSON("application/json;charset=UTF-8", "json");

    private final String contentType;
    private final String extension;

    ReportExportFormat(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }
}
