package de.blockmakro.core.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Ein Block auf der Arbeitsfläche mit seinen Eingaben und allem, was an ihm hängt. */
public final class Block {
    public final int id;
    public final BlockDef def;
    /** Getippte oder gewählte Werte. Bleiben auch unter einem eingesteckten Block erhalten. */
    public final Map<String, String> lit = new LinkedHashMap<>();
    /** Eingesteckte Werteblöcke. */
    public final Map<String, Block> plug = new LinkedHashMap<>();
    public final Block[] branch;
    public Block next;
    /** Vorgänger oder umschließender Block, null bei einem eigenen Skript. */
    public Block parent;
    /** Lage auf der Arbeitsfläche, nur für den obersten Block eines Skripts. */
    public double x;
    public double y;
    /** Nur bei eigenen Blöcken gesetzt. */
    public Proc proc;
    /** Unveränderte Daten eines unbekannten Blocks. */
    public Map<String, Object> raw;

    public Block(int id, BlockDef def) {
        this.id = id;
        this.def = def;
        this.branch = new Block[def.branches];
        for (InputDef in : def.inputs) {
            lit.put(in.name(), in.def());
        }
    }

    public Block with(String name, String value) {
        lit.put(name, value);
        return this;
    }

    public Block with(String name, Block value) {
        value.parent = this;
        plug.put(name, value);
        return this;
    }

    /** Eingabefelder. Bei eigenen Blöcken richten sie sich nach den Parametern. */
    public List<InputDef> inputs() {
        return proc != null && def.op.equals("own.call") ? proc.inputs() : def.inputs;
    }

    public Block tail() {
        Block b = this;
        while (b.next != null) {
            b = b.next;
        }
        return b;
    }

    public Block root() {
        Block b = this;
        while (b.parent != null) {
            b = b.parent;
        }
        return b;
    }

    /** Ist der andere Block dieser hier oder hängt er irgendwo an ihm? */
    public boolean contains(Block other) {
        for (Block b = other; b != null; b = b.parent) {
            if (b == this) {
                return true;
            }
        }
        return false;
    }

    public void setNext(Block b) {
        next = b;
        if (b != null) {
            b.parent = this;
        }
    }

    public void setBranch(int i, Block b) {
        branch[i] = b;
        if (b != null) {
            b.parent = this;
        }
    }

    /** Löst den Block samt allem darunter von seinem Platz. */
    public void detach() {
        if (parent == null) {
            return;
        }
        if (parent.next == this) {
            parent.next = null;
        }
        for (int i = 0; i < parent.branch.length; i++) {
            if (parent.branch[i] == this) {
                parent.branch[i] = null;
            }
        }
        parent.plug.values().removeIf(b -> b == this);
        parent = null;
    }

    /** Besucht diesen Block, seine Eingaben, Zweige und alle Nachfolger. */
    public void forEach(Consumer<Block> visitor) {
        for (Block b = this; b != null; b = b.next) {
            visitor.accept(b);
            for (Block p : List.copyOf(b.plug.values())) {
                p.forEach(visitor);
            }
            for (Block c : b.branch) {
                if (c != null) {
                    c.forEach(visitor);
                }
            }
        }
    }
}
