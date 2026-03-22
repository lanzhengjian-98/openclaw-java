package io.openclaw.skill.builtin;

import io.openclaw.skill.Skill;

/** Simple echo skill — returns the input unchanged. Useful for testing. */
public class EchoSkill implements Skill {

    @Override
    public String getName() { return "echo"; }

    @Override
    public String getDescription() { return "Echoes the input back to the caller. Useful for testing connectivity."; }

    @Override
    public String execute(String input) { return input; }
}
