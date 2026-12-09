package com.sescam.radiodiagnostics.client.analytics;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OperationalReportFormTest {

    @Test
    void acceptsValidFilterConfiguration() {
        OperationalReportForm form = new OperationalReportForm();
        form.setReportType("OCCUPANCY");
        form.setFromDate(LocalDate.of(2026, 12, 1));
        form.setToDate(LocalDate.of(2026, 12, 7));
        form.setModality("CT");
        form.setResourceId("CT-ROOM-1");
        form.setLocationId("LOC-MAIN");

        assertThat(form.validate()).isEmpty();
    }

    @Test
    void flagsInvalidTypeDatesAndCharactersA2() {
        OperationalReportForm form = new OperationalReportForm();
        form.setReportType("UNKNOWN");
        form.setFromDate(LocalDate.of(2026, 12, 10));
        form.setToDate(LocalDate.of(2026, 12, 1));
        form.setModality("CT;DROP");

        Map<String, String> errors = form.validate();
        assertThat(errors).containsKeys("reportType", "toDate", "modality");
    }

    @Test
    void flagsExcessiveDateRange() {
        OperationalReportForm form = new OperationalReportForm();
        form.setReportType("CAPACITY");
        form.setFromDate(LocalDate.of(2025, 1, 1));
        form.setToDate(LocalDate.of(2026, 12, 31));

        assertThat(form.validate()).containsKey("dateRange");
    }
}
