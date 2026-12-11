package com.sescam.radiodiagnostics.common.analytics;

/**
 * One group of a usage report (UC-ADM-05): counts only, so no personal or clinical data is exposed.
 *
 * @param group          day ({@code 2026-12-07}), module name or action name, depending on the grouping
 * @param actions        audited actions in the group
 * @param distinctUsers  distinct actors in the group
 * @param accessDenials  actions ending in {@code _ACCESS_DENIED}
 * @param failures       actions ending in {@code _FAILED}
 */
public record UsageBreakdownRowDTO(
        String group,
        long actions,
        long distinctUsers,
        long accessDenials,
        long failures
) {
}
