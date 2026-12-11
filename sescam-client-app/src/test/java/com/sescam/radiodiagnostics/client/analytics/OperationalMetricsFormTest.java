package com.sescam.radiodiagnostics.client.analytics;

import com.sescam.radiodiagnostics.common.analytics.MetricsFilterDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class OperationalMetricsFormTest {

    private static OperationalMetricsForm form(String from, String to, String exam) {
        OperationalMetricsForm form = new OperationalMetricsForm();
        form.setFromDate(from);
        form.setToDate(to);
        form.setExamTypeCode(exam);
        return form;
    }

    @Test
    void defaultsToTheLastThirtyDays() {
        OperationalMetricsForm form = new OperationalMetricsForm();
        form.applyDefaults(LocalDate.of(2026, 12, 8));
        assertThat(form.getFromDate()).isEqualTo("2026-11-08");
        assertThat(form.getToDate()).isEqualTo("2026-12-08");

        OperationalMetricsForm chosen = form("2026-01-01", null, null);
        chosen.applyDefaults(LocalDate.of(2026, 12, 8));
        assertThat(chosen.getToDate()).isNull();
    }

    @Test
    void buildsTheServerFilter() {
        OperationalMetricsForm form = form(" 2026-12-01 ", "2026-12-07", " ct-head ");
        form.setModality(ModalityType.CT);
        form.setPriority(PriorityLevel.STAT_URGENT);

        assertThat(form.validate()).isEmpty();
        MetricsFilterDTO filter = form.toFilter("dr-1", "PHYSICIAN");
        assertThat(filter.fromDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(filter.examTypeCode()).isEqualTo("CT-HEAD");
        assertThat(filter.modality()).isEqualTo(ModalityType.CT);
        assertThat(filter.priority()).isEqualTo(PriorityLevel.STAT_URGENT);
        assertThat(filter.actorId()).isEqualTo("dr-1");
        assertThat(form("2026-12-01", "2026-12-07", " ").toFilter("dr-1", "PHYSICIAN").examTypeCode()).isNull();
    }

    @Test
    void checksTheDates() {
        assertThat(form(null, "", null).validate()).containsOnlyKeys("fromDate", "toDate");
        assertThat(form("01/12/2026", "2026-12-07", null).validate()).containsOnlyKeys("fromDate");
        assertThat(form("2026-12-07", "2026-12-01", null).validate()).containsEntry("toDate",
                "The end date must not be before the start date.");
        assertThat(form("2025-01-01", "2026-12-01", null).validate().get("toDate")).contains("366");
    }

    @Test
    void checksTheProcedureCode() {
        assertThat(form("2026-12-01", "2026-12-07", "CT HEAD;").validate()).containsOnlyKeys("examTypeCode");
    }
}
