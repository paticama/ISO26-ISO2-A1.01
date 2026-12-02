package com.sescam.radiodiagnostics.orders.internal;

import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class RecurrenceCalculatorTest {

    private final RecurrenceCalculator calculator = new RecurrenceCalculator();

    @Test
    @DisplayName("Due dates are start + n x interval (3 months x 4)")
    void quarterly() {
        assertThat(calculator.dueDates(LocalDate.of(2026, 12, 2), RecurrenceInterval.THREE_MONTHS, 4))
                .containsExactly(LocalDate.of(2027, 3, 2), LocalDate.of(2027, 6, 2),
                        LocalDate.of(2027, 9, 2), LocalDate.of(2027, 12, 2));
    }

    @Test
    @DisplayName("Month-end start does not drift: 31 Jan + 3 = 30 Apr, + 6 = 31 Jul")
    void monthEndDoesNotDrift() {
        assertThat(calculator.dueDates(LocalDate.of(2027, 1, 31), RecurrenceInterval.THREE_MONTHS, 2))
                .containsExactly(LocalDate.of(2027, 4, 30), LocalDate.of(2027, 7, 31));
    }

    @Test
    @DisplayName("Leap day + 12 months falls on 28 Feb")
    void leapDay() {
        assertThat(calculator.dueDates(LocalDate.of(2028, 2, 29), RecurrenceInterval.TWELVE_MONTHS, 1))
                .containsExactly(LocalDate.of(2029, 2, 28));
    }

    @ParameterizedTest
    @CsvSource({"THREE_MONTHS, 8", "SIX_MONTHS, 4", "TWELVE_MONTHS, 2"})
    @DisplayName("The 24-month horizon is accepted, one more follow-up is not")
    void horizon(RecurrenceInterval interval, int max) {
        assertThat(interval.maxOccurrences()).isEqualTo(max);
        assertThat(calculator.dueDates(LocalDate.of(2026, 1, 1), interval, max)).hasSize(max)
                .last().isEqualTo(LocalDate.of(2028, 1, 1));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> calculator.dueDates(LocalDate.of(2026, 1, 1), interval, max + 1));
    }

    @Test
    @DisplayName("Zero follow-ups and null arguments are rejected")
    void invalidArguments() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> calculator.dueDates(LocalDate.of(2026, 1, 1), RecurrenceInterval.SIX_MONTHS, 0));
        assertThatNullPointerException()
                .isThrownBy(() -> calculator.dueDates(null, RecurrenceInterval.SIX_MONTHS, 1));
        assertThatNullPointerException()
                .isThrownBy(() -> calculator.dueDates(LocalDate.of(2026, 1, 1), null, 1));
    }
}
