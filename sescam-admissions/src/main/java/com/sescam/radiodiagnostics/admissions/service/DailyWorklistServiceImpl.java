package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import com.sescam.radiodiagnostics.common.admissions.DailyWorklistService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;

/** @deprecated Use {@link WorklistServiceImpl}; retained as a source-compatible alias. */
@Deprecated
public class DailyWorklistServiceImpl extends WorklistServiceImpl implements DailyWorklistService {
    public DailyWorklistServiceImpl(BookingRepository bookings, WorklistRepository worklists,
                                    AccessControlService access, AuditService audit, Clock clock) {
        super(bookings, worklists, access, audit, clock);
    }
}
