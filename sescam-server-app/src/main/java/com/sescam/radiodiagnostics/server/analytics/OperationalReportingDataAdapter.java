package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.domain.WaitlistEntry;
import com.sescam.radiodiagnostics.admissions.domain.WorklistItem;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.WaitlistRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.analytics.BookingOutcomeSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.OperationalDataGateway;
import com.sescam.radiodiagnostics.common.analytics.ScheduleCapacitySnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.WaitlistSnapshotEntryDTO;
import com.sescam.radiodiagnostics.common.analytics.WorklistSnapshotEntryDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleSearchCriteriaDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleStatus;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.schedules.domain.Schedule;
import com.sescam.radiodiagnostics.schedules.repository.ScheduleRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Read-only server adapter implementing C10's {@link OperationalDataGateway} over C3 (schedules)
 * and C5 (bookings, waitlist, worklist). Never mutates any operational record (UC-AAD-06).
 */
public class OperationalReportingDataAdapter implements OperationalDataGateway {

    private final ScheduleRepository scheduleRepository;
    private final BookingRepository bookingRepository;
    private final WaitlistRepository waitlistRepository;
    private final WorklistRepository worklistRepository;

    public OperationalReportingDataAdapter(ScheduleRepository scheduleRepository,
                                           BookingRepository bookingRepository,
                                           WaitlistRepository waitlistRepository,
                                           WorklistRepository worklistRepository) {
        this.scheduleRepository = Objects.requireNonNull(scheduleRepository, "scheduleRepository must not be null");
        this.bookingRepository = Objects.requireNonNull(bookingRepository, "bookingRepository must not be null");
        this.waitlistRepository = Objects.requireNonNull(waitlistRepository, "waitlistRepository must not be null");
        this.worklistRepository = Objects.requireNonNull(worklistRepository, "worklistRepository must not be null");
    }

    @Override
    public List<ScheduleCapacitySnapshotDTO> readScheduleCapacity(LocalDate from, LocalDate to,
                                                                  String modality, String resourceId,
                                                                  String locationId) {
        List<Schedule> all = scheduleRepository.search(ScheduleSearchCriteriaDTO.all());
        List<ScheduleCapacitySnapshotDTO> snapshots = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Schedule schedule : all) {
            ScheduleDTO dto = schedule.toDTO(now);
            LocalDate date = dto.start().toLocalDate();
            if (isOutsideRange(date, from, to)) continue;
            if (!matchesFilter(dto.modality(), modality)) continue;
            if (!matchesFilter(dto.resourceId(), resourceId)) continue;
            if (!matchesFilter(dto.locationId(), locationId)) continue;

            int totalSlots = dto.slots().stream().mapToInt(SlotDTO::capacity).sum();
            int bookedSlots = dto.slots().stream().mapToInt(SlotDTO::bookedCount).sum();
            int blockedSlots = dto.status() == ScheduleStatus.OPEN ? 0 : Math.max(0, totalSlots - bookedSlots);
            int availableSlots = dto.status() == ScheduleStatus.OPEN
                    ? dto.slots().stream().mapToInt(SlotDTO::freeCapacity).sum()
                    : 0;

            snapshots.add(new ScheduleCapacitySnapshotDTO(
                    dto.scheduleId(), dto.resourceId(), dto.locationId(), dto.modality(),
                    date, totalSlots, bookedSlots, blockedSlots, availableSlots));
        }
        return snapshots;
    }

    @Override
    public List<BookingOutcomeSnapshotDTO> readBookingOutcomes(LocalDate from, LocalDate to,
                                                               String modality, String resourceId,
                                                               String locationId) {
        return bookingRepository.findAll().stream()
                .filter(b -> b.getScheduledStart() != null)
                .filter(b -> !isOutsideRange(b.getScheduledStart().toLocalDate(), from, to))
                .filter(b -> matchesFilter(b.getModality(), modality))
                .filter(b -> matchesFilter(b.getResourceId(), resourceId))
                .filter(b -> matchesFilter(b.getLocationId(), locationId))
                .map(b -> new BookingOutcomeSnapshotDTO(
                        b.getBookingId(), b.getOrderId(), b.getModality(),
                        b.getResourceId(), b.getLocationId(),
                        b.getScheduledStart().toLocalDate(),
                        b.getStatus() != null ? b.getStatus().name() : null))
                .toList();
    }

    @Override
    public List<WaitlistSnapshotEntryDTO> readWaitlistEntries(String modality) {
        List<WaitlistEntry> active = waitlistRepository.findActive();
        List<WaitlistSnapshotEntryDTO> result = new ArrayList<>();
        for (WaitlistEntry entry : active) {
            WaitlistEntryDTO dto = entry.toDTO(0);
            if (!matchesFilter(dto.modality(), modality)) continue;
            result.add(new WaitlistSnapshotEntryDTO(
                    dto.entryId(),
                    dto.modality(),
                    dto.priority() != null ? dto.priority().name() : null,
                    dto.requestedAt(),
                    dto.status() != null ? dto.status().name() : null));
        }
        return result;
    }

    @Override
    public List<WorklistSnapshotEntryDTO> readWorklistEntries(LocalDate from, LocalDate to,
                                                              String modality, String resourceId) {
        List<WorklistSnapshotEntryDTO> result = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            for (WorklistItem item : worklistRepository.findByDate(day)) {
                WorklistItemDTO dto = item.toDTO();
                if (!matchesFilter(dto.modality(), modality)) continue;
                if (!matchesFilter(dto.resourceId(), resourceId)) continue;
                result.add(new WorklistSnapshotEntryDTO(
                        dto.bookingId(),
                        dto.modality(),
                        dto.resourceId(),
                        day,
                        dto.operationalStatus() != null ? dto.operationalStatus().name() : null));
            }
        }
        return result;
    }

    private static boolean isOutsideRange(LocalDate date, LocalDate from, LocalDate to) {
        return date == null || date.isBefore(from) || date.isAfter(to);
    }

    private static boolean matchesFilter(String actual, String filter) {
        return filter == null || filter.isBlank()
                || (actual != null && actual.trim().equalsIgnoreCase(filter.trim()));
    }
}
