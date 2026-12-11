package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class OperationalMetricsExceptionHandlerTest {

    private final OperationalMetricsExceptionHandler handler = new OperationalMetricsExceptionHandler();

    @Test
    void mapsExportFailuresTo502() {
        var response = handler.handleExportFailure(new ReportExportException("broken", null));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).containsEntry("code", "REPORT_EXPORT_FAILED");
    }

    @Test
    void mapsUnavailableSourcesTo503() {
        var response = handler.handleSourceUnavailable(new ReportingSourceUnavailableException("down", null));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("code", "SERVICE_UNAVAILABLE");
    }
}
