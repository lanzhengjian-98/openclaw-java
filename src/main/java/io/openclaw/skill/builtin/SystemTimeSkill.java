package io.openclaw.skill.builtin;

import io.openclaw.skill.Skill;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/** Returns the current system date and time in ISO-8601 format. */
public class SystemTimeSkill implements Skill {

    @Override
    public String getName() { return "system-time"; }

    @Override
    public String getDescription() { return "Returns the current system date and time."; }

    @Override
    public String execute(String input) {
        return ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
