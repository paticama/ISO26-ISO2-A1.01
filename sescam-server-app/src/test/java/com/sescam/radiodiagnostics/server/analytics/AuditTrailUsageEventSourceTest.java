package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.analytics.UsageEventBatchDTO;
import com.sescam.radiodiagnostics.common.security.AuditQueryFailedException;
import com.sescam.radiodiagnostics.common.security.AuditQueryService;
import com.sescam.radiodiagnostics.common.security.AuditQueryTooBroadException;
import com.sescam.radiodiagnostics.common.security.AuditRecordDTO;
import com.sescam.radiodiagnostics.common.security.AuditResultStatus;
import com.sescam.radiodiagnostics.common.security.AuditSearchCriteriaDTO;
import com.sescam.radiodiagnostics.common.security.AuditSearchResultDTO;
import com.sescam.radiodiagnostics.common.security.InvalidAuditQueryException;
import com.sescam.radiodiagnostics.common.security.UnauthorizedAuditAccessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditTrailUsageEventSourceTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 3);

    private AuditQueryService query;
    private AuditTrailUsageEventSource source;

    @BeforeEach
    void setUp() {
        query = mock(AuditQueryService.class);
        source = new AuditTrailUsageEventSource(query, MADRID);
    }

    private static AuditSearchResultDTO result(AuditRecordDTO... records) {
        return new AuditSearchResultDTO(null, AuditResultStatus.MATCHES_FOUND, records.length, List.of(records));
    }

    private static AuditRecordDTO rec(String ts, String actor, String action) {
        return new AuditRecordDTO("e", 1, Instant.parse(ts), actor, action, "secret-resource", "old", "new", "details");
    }

    @Test
    void readsTheWholePeriodWithOneInclusiveSearchInMadridTime() {
        when(query.searchEvents(any(), eq("admin-1"), eq("SYSTEM_ADMINISTRATOR")))
                .thenReturn(result(rec("2026-12-01T09:00:00Z", "u1", "ORDER_CREATED")));

        UsageEventBatchDTO batch = source.readEvents(FROM, TO, "admin-1", "SYSTEM_ADMINISTRATOR");

        assertThat(batch.unreadDays()).isEmpty();
        assertThat(batch.events()).singleElement().satisfies(e -> {
            assertThat(e.actorId()).isEqualTo("u1");
            assertThat(e.action()).isEqualTo("ORDER_CREATED");
            assertThat(e.timestamp()).isEqualTo(Instant.parse("2026-12-01T09:00:00Z"));
        });
        ArgumentCaptor<AuditSearchCriteriaDTO> c = ArgumentCaptor.forClass(AuditSearchCriteriaDTO.class);
        verify(query).searchEvents(c.capture(), eq("admin-1"), eq("SYSTEM_ADMINISTRATOR"));
        // Madrid is UTC+1 in December: 1 Dec 00:00 local is 30 Nov 23:00 UTC; the end is the last nanosecond of 3 Dec.
        assertThat(c.getValue().from()).isEqualTo(Instant.parse("2026-11-30T23:00:00Z"));
        assertThat(c.getValue().to()).isEqualTo(Instant.parse("2026-12-03T23:00:00Z").minusNanos(1));
        assertThat(c.getValue().performedBy()).isNull();
        assertThat(c.getValue().action()).isNull();
        assertThat(c.getValue().resourceKey()).isNull();
    }

    @Test
    void thirtyOneDaysFitTheAuditRangeLimitInWinterTime() {
        when(query.searchEvents(any(), any(), any())).thenReturn(result());
        source.readEvents(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "a", "ADMIN");

        ArgumentCaptor<AuditSearchCriteriaDTO> c = ArgumentCaptor.forClass(AuditSearchCriteriaDTO.class);
        verify(query).searchEvents(c.capture(), any(), any());
        assertThat(java.time.Duration.between(c.getValue().from(), c.getValue().to()))
                .isLessThanOrEqualTo(java.time.Duration.ofDays(31));
    }

    @Test
    void tooBroadPeriodIsReadDayByDay() {
        when(query.searchEvents(any(), any(), any())).thenAnswer(inv -> {
            AuditSearchCriteriaDTO c = inv.getArgument(0);
            if (c.to().isAfter(c.from().plusSeconds(86_400 + 3_600))) {
                throw new AuditQueryTooBroadException("too broad", 500, 900);
            }
            return result(rec(c.from().plusSeconds(3600).toString(), "u1", "ORDER_CREATED"));
        });

        UsageEventBatchDTO batch = source.readEvents(FROM, TO, "admin-1", "ADMIN");

        assertThat(batch.events()).hasSize(3);
        assertThat(batch.unreadDays()).isEmpty();
        verify(query, times(4)).searchEvents(any(), any(), any());
    }

    @Test
    void dayBoundariesFollowMadridTimeAcrossTheDstChange() {
        LocalDate dstDay = LocalDate.of(2026, 3, 29);  // 23 hours long in Madrid
        when(query.searchEvents(any(), any(), any()))
                .thenThrow(new AuditQueryTooBroadException("too broad", 500, 900))
                .thenReturn(result());

        source.readEvents(dstDay, dstDay, "a", "ADMIN");

        ArgumentCaptor<AuditSearchCriteriaDTO> c = ArgumentCaptor.forClass(AuditSearchCriteriaDTO.class);
        verify(query, times(2)).searchEvents(c.capture(), any(), any());
        AuditSearchCriteriaDTO day = c.getAllValues().get(1);
        assertThat(day.from()).isEqualTo(Instant.parse("2026-03-28T23:00:00Z"));
        assertThat(day.to()).isEqualTo(Instant.parse("2026-03-29T22:00:00Z").minusNanos(1));
    }

    @Test
    void aDayThatIsStillTooBroadIsReportedAsUnread() {
        when(query.searchEvents(any(), any(), any())).thenAnswer(inv -> {
            AuditSearchCriteriaDTO c = inv.getArgument(0);
            Instant dec2Start = Instant.parse("2026-12-01T23:00:00Z");
            if (c.from().isBefore(dec2Start) && c.to().isAfter(dec2Start) || c.from().equals(dec2Start)) {
                throw new AuditQueryTooBroadException("too broad", 500, 900);
            }
            return result(rec(c.from().plusSeconds(60).toString(), "u1", "ORDER_CREATED"));
        });

        UsageEventBatchDTO batch = source.readEvents(FROM, TO, "admin-1", "ADMIN");

        assertThat(batch.unreadDays()).containsExactly(LocalDate.of(2026, 12, 2));
        assertThat(batch.events()).hasSize(2);
    }

    @Test
    void unauthorizedAuditAccessBecomesUnauthorizedReportAccess() {
        when(query.searchEvents(any(), any(), any())).thenThrow(new UnauthorizedAuditAccessException("no"));
        assertThatThrownBy(() -> source.readEvents(FROM, TO, "u", "ADMISSIONS_STAFF"))
                .isInstanceOf(UnauthorizedReportAccessException.class);
    }

    @Test
    void queryFailureAndInvalidQueryBecomeSourceUnavailable() {
        when(query.searchEvents(any(), any(), any()))
                .thenThrow(new AuditQueryFailedException("down", new RuntimeException()));
        assertThatThrownBy(() -> source.readEvents(FROM, TO, "u", "ADMIN"))
                .isInstanceOf(ReportingSourceUnavailableException.class);

        org.mockito.Mockito.doThrow(new InvalidAuditQueryException("bad")).when(query).searchEvents(any(), any(), any());
        assertThatThrownBy(() -> source.readEvents(FROM, TO, "u", "ADMIN"))
                .isInstanceOf(ReportingSourceUnavailableException.class);
    }

    @Test
    void failureWhileReadingDayByDayAbortsTheReport() {
        when(query.searchEvents(any(), any(), any()))
                .thenThrow(new AuditQueryTooBroadException("too broad", 500, 900))
                .thenReturn(result())
                .thenThrow(new AuditQueryFailedException("down", new RuntimeException()));
        assertThatThrownBy(() -> source.readEvents(FROM, TO, "u", "ADMIN"))
                .isInstanceOf(ReportingSourceUnavailableException.class);
    }

    @Test
    void otherRuntimeExceptionsPropagateUntouched() {
        IllegalStateException boom = new IllegalStateException("boom");
        when(query.searchEvents(any(), any(), any())).thenThrow(boom);
        assertThatThrownBy(() -> source.readEvents(FROM, TO, "u", "ADMIN")).isSameAs(boom);
    }

    @Test
    void constructorRejectsNulls() {
        assertThatThrownBy(() -> new AuditTrailUsageEventSource(null, MADRID)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AuditTrailUsageEventSource(query, null)).isInstanceOf(NullPointerException.class);
    }
}
