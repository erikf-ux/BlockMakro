package de.blockmakro.core.model;

import java.util.ArrayList;
import java.util.List;

/** Ein selbst gebauter Block mit Namen und Parametern. */
public final class Proc {
    public record Param(String name, boolean bool) {
    }

    public final String id;
    public String name;
    public final List<Param> params = new ArrayList<>();

    public Proc(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public List<InputDef> inputs() {
        List<InputDef> out = new ArrayList<>();
        for (Param p : params) {
            out.add(new InputDef(p.name(), p.bool() ? InputDef.Kind.BOOL : InputDef.Kind.TEXT,
                    p.bool() ? "" : "1", List.of()));
        }
        return out;
    }
}
