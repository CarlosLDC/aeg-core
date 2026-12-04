package com.aeg.core.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.TransmissionRow;
import com.aeg.core.report.TransmissionSelection.VisitMark;

class TransmissionSelectionTest {

    @Test
    void emittedZIsTheNewestVisitAndMissingVisitsStayBlank() {
        EnajenacionRow withVisits = EnajenacionRow.sale(
                "GRA0000001", LocalDate.of(2026, 1, 1), "Miranda", "KINPE", "J-1", false, null, "A", "J-2");
        EnajenacionRow withoutVisits = EnajenacionRow.sale(
                "GRA0000002", LocalDate.of(2026, 1, 2), "Miranda", "KINPE", "J-1", false, null, "B", "J-3");
        List<VisitMark> visits = List.of(
                new VisitMark("gra0000001", 10, OffsetDateTime.of(2026, 3, 1, 10, 0, 0, 0, ZoneOffset.ofHours(-4)), 1),
                new VisitMark("GRA0000001", 40, OffsetDateTime.of(2026, 5, 2, 8, 0, 0, 0, ZoneOffset.ofHours(-4)), 2),
                new VisitMark("GRA0000001", 99, OffsetDateTime.of(2026, 4, 1, 8, 0, 0, 0, ZoneOffset.ofHours(-4)), 9));

        List<TransmissionRow> rows = TransmissionSelection.select(List.of(withVisits, withoutVisits), visits);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).emittedNumber()).isEqualTo(40);
        assertThat(rows.get(0).emittedDate()).isEqualTo(LocalDate.of(2026, 5, 2));
        assertThat(rows.get(1).emittedNumber()).isNull();
        assertThat(rows.get(1).emittedDate()).isNull();
    }
}
