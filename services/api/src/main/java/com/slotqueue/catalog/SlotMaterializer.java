package com.slotqueue.catalog;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Component
public class SlotMaterializer {

    private final JdbcTemplate jdbc;

    public SlotMaterializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int materialize(Resource resource, LocalDateTime from, LocalDateTime to, ZoneId zone) {
        int inserted = 0;
        int slotMinutes = resource.getSlotMinutes();

        LocalDate startDate = from.atZone(zone).toLocalDate();
        LocalDate endDate = to.atZone(zone).toLocalDate();

        for (LocalDate day = startDate; !day.isAfter(endDate); day = day.plusDays(1)) {
            DayOfWeek dow = day.getDayOfWeek();
            // weekly_schedule es JSON; por simplicidad leemos apertura/cierre por dia de semana.
            // Si no hay horario definido, saltamos el dia.
            String schedule = resource.getWeeklySchedule();
            if (schedule == null || schedule.isBlank()) continue;

            LocalTime open = parseTime(schedule, dow, "open");
            LocalTime close = parseTime(schedule, dow, "close");
            if (open == null || close == null) continue;

            LocalDateTime slotStart = LocalDateTime.of(day, open);
            while (slotStart.plusMinutes(slotMinutes).isBefore(to.plusSeconds(1)) ||
                   slotStart.plusMinutes(slotMinutes).equals(to)) {
                LocalDateTime slotEnd = slotStart.plusMinutes(slotMinutes);
                if (slotEnd.isAfter(to)) break;
                if (slotStart.isBefore(from)) {
                    slotStart = slotStart.plusMinutes(slotMinutes);
                    continue;
                }
                int count = jdbc.update(
                    "INSERT INTO time_slots (id, tenant_id, resource_id, starts_at, ends_at, version, created_at) " +
                    "VALUES (?, ?, ?, ?, ?, 1, now()) " +
                    "ON CONFLICT (resource_id, starts_at) DO NOTHING",
                    UUID.randomUUID(), resource.getTenantId(), resource.getId(),
                    slotStart, slotEnd);
                if (count > 0) inserted++;
                slotStart = slotEnd;
            }
        }
        return inserted;
    }

    private LocalTime parseTime(String schedule, DayOfWeek dow, String field) {
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(schedule);
            com.fasterxml.jackson.databind.JsonNode dayNode = node.path(dow.name().toLowerCase());
            if (dayNode.isMissingNode() || !dayNode.isObject()) return null;
            String value = dayNode.path(field).asText();
            if (value == null || value.isBlank()) return null;
            return LocalTime.parse(value);
        } catch (Exception e) {
            return null;
        }
    }
}
