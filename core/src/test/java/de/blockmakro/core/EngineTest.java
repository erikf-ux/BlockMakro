package de.blockmakro.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import de.blockmakro.core.game.GameApi.Key;
import de.blockmakro.core.model.Block;
import de.blockmakro.core.model.Proc;
import de.blockmakro.core.run.Engine;
import java.util.List;
import org.junit.Test;

/** Schleifen, Bedingungen, Variablen, Ereignisse und die Schutzregeln der Ausführung. */
public class EngineTest {
    private final Kit k = new Kit();

    private double num(String name) {
        return Values.num(k.engine.var(name));
    }

    @Test
    public void repeatRunsExactlyAsOftenAsAsked() {
        k.start(k.in(k.b("ctl.repeat", "n", 7), k.b("var.change", "v", "a", "x", 1))).run(100);
        assertEquals(7, num("a"), 0);
        assertEquals("Fertig.", k.engine.notice().text().de());
    }

    @Test
    public void repeatWithZeroNegativeAndRoundedCount() {
        k.start(k.in(k.b("ctl.repeat", "n", 0), k.b("var.change", "v", "a")),
                k.in(k.b("ctl.repeat", "n", -3), k.b("var.change", "v", "a")),
                k.in(k.b("ctl.repeat", "n", "2,6"), k.b("var.change", "v", "b"))).run(100);
        assertEquals(0, num("a"), 0);
        assertEquals(3, num("b"), 0);
    }

    @Test
    public void whileChecksBeforeEveryRound() {
        k.start(k.b("var.set", "v", "a", "x", 0),
                k.in(k.b("ctl.while", "c", k.b("op.lt", "a", k.var("a"), "b", 5)), k.b("var.change", "v", "a")),
                k.b("var.set", "v", "danach", "x", "ja")).run(100);
        assertEquals(5, num("a"), 0);
        assertEquals("ja", k.engine.var("danach"));
    }

    @Test
    public void whileWithEmptyConditionNeverRuns() {
        k.start(k.in(k.b("ctl.while"), k.b("var.change", "v", "a"))).run(20);
        assertEquals(0, num("a"), 0);
        assertEquals(Engine.State.IDLE, k.engine.state());
    }

    @Test
    public void untilStopsWhenTrue() {
        k.start(k.in(k.b("ctl.until", "c", k.b("op.eq", "a", k.var("a"), "b", 4)), k.b("var.change", "v", "a"))).run(100);
        assertEquals(4, num("a"), 0);
    }

    @Test
    public void nestedLoopsMultiply() {
        k.start(k.in(k.b("ctl.repeat", "n", 6), k.in(k.b("ctl.repeat", "n", 7), k.b("var.change", "v", "a")))).run(200);
        assertEquals(42, num("a"), 0);
    }

    @Test
    public void countingLoopSetsItsVariable() {
        k.start(k.in(k.b("ctl.count", "v", "i", "a", 3, "b", 6), k.b("var.change", "v", "sum", "x", k.var("i")))).run(100);
        assertEquals(18, num("sum"), 0);
        assertEquals(6, num("i"), 0);
    }

    @Test
    public void ifAndElseTakeTheRightBranch() {
        Block yes = k.in(k.in(k.b("ctl.ifelse", "c", k.b("op.true")), 0, k.b("var.set", "v", "a", "x", "ja")), 1,
                k.b("var.set", "v", "a", "x", "nein"));
        Block no = k.in(k.in(k.b("ctl.ifelse", "c", k.b("op.false")), 0, k.b("var.set", "v", "b", "x", "ja")), 1,
                k.b("var.set", "v", "b", "x", "nein"));
        k.start(yes, no, k.in(k.b("ctl.if"), k.b("var.set", "v", "c", "x", "nie"))).run(20);
        assertEquals("ja", k.engine.var("a"));
        assertEquals("nein", k.engine.var("b"));
        assertEquals(0, num("c"), 0);
    }

    @Test
    public void breakLeavesOnlyTheInnerLoop() {
        k.start(k.in(k.b("ctl.repeat", "n", 3),
                k.in(k.b("ctl.forever"), k.b("var.change", "v", "a"),
                        k.in(k.b("ctl.if", "c", k.b("op.true")), k.b("ctl.break"))))).run(100);
        assertEquals("innere Schleife bricht je Durchlauf einmal ab", 3, num("a"), 0);
        assertEquals(Engine.State.IDLE, k.engine.state());
    }

    @Test
    public void continueSkipsTheRestOfTheRound() {
        k.start(k.in(k.b("ctl.count", "v", "i", "a", 1, "b", 10),
                k.in(k.b("ctl.if", "c", k.b("op.eq", "a", k.b("op.mod", "a", k.var("i"), "b", 2), "b", 0)), k.b("ctl.continue")),
                k.b("var.change", "v", "odd"))).run(100);
        assertEquals(5, num("odd"), 0);
    }

    @Test
    public void breakOutsideOfLoopIsReportedAtTheBlock() {
        Block b = k.b("ctl.break");
        k.start(b).run(5);
        assertEquals("Das geht nur in einer Schleife.", k.error());
        assertEquals(b.id, k.engine.notice().blockId());
    }

    @Test(timeout = 2000)
    public void endlessEmptyLoopsNeverFreeze() {
        k.start(k.in(k.b("ctl.forever")));
        k.start(k.in(k.b("ctl.while", "c", k.b("op.true"))));
        k.start(k.in(k.b("ctl.forever"), k.in(k.b("ctl.forever"), k.b("var.change", "v", "a"))));
        assertEquals(500, k.run(500));
        assertTrue("Rechenschleifen laufen mehrmals je Tick", num("a") > 5000);
    }

    @Test
    public void sensorLoopRunsOncePerTick() {
        k.start(k.in(k.b("ctl.forever"), k.in(k.b("ctl.if", "c", k.b("sen.free")), k.b("act.say", "text", "x")))).run(10);
        assertEquals(10, k.game.said.size());
    }

    @Test
    public void waitTakesTheRightTime() {
        k.start(k.b("ctl.wait", "n", "1,5"), k.b("act.say", "text", "fertig"));
        k.run(30);
        assertTrue(k.game.said.isEmpty());
        k.more(2);
        assertEquals(List.of("fertig"), k.game.said);
    }

    @Test
    public void waitUntilWaitsForTheCondition() {
        k.start(k.b("ctl.waituntil", "c", k.b("sen.time", "what", "night")), k.b("act.say", "text", "Nacht"));
        k.run(40);
        assertTrue(k.game.said.isEmpty());
        k.game.time = 14000;
        k.more(3);
        assertEquals(1, k.game.said.size());
    }

    @Test
    public void scriptsRunSideBySide() {
        k.start(k.in(k.b("ctl.repeat", "n", 5), k.b("ctl.wait", "n", 0.1), k.b("var.change", "v", "a")));
        k.start(k.in(k.b("ctl.repeat", "n", 5), k.b("ctl.wait", "n", 0.1), k.b("var.change", "v", "b")));
        k.run(6);
        assertEquals(num("a"), num("b"), 0);
        assertTrue(num("a") > 0);
    }

    @Test
    public void messagesWakeScriptsAndWaitWaits() {
        k.start(k.b("event.sendwait", "msg", "los"), k.b("act.say", "text", "danach"));
        k.script(k.b("event.message", "msg", "los"), k.b("ctl.wait", "n", 1), k.b("act.say", "text", "zuerst"));
        k.run(60);
        assertEquals(List.of("zuerst", "danach"), k.game.said);
    }

    @Test
    public void keyEventFiresOncePerPress() {
        k.script(k.b("event.key", "key", "key.keyboard.r"), k.b("var.change", "v", "a"));
        k.run(5);
        k.game.keys.add("key.keyboard.r");
        k.more(10);
        k.game.keys.clear();
        k.more(5);
        k.game.keys.add("key.keyboard.r");
        k.more(5);
        assertEquals(2, num("a"), 0);
        assertEquals("wartet weiter auf Ereignisse", Engine.State.RUNNING, k.engine.state());
    }

    @Test
    public void healthInventoryAndConditionEvents() {
        k.script(k.b("event.health", "n", 10), k.b("act.say", "text", "Leben"));
        k.script(k.b("event.full"), k.b("act.say", "text", "voll"));
        k.script(k.b("event.when", "c", k.b("sen.time", "what", "night")), k.b("act.say", "text", "Nacht"));
        k.run(5);
        assertTrue(k.game.said.isEmpty());
        k.game.health = 6;
        k.more(5);
        for (int i = 0; i < 36; i++) {
            k.game.give(i, "dirt", 1);
        }
        k.more(5);
        k.game.time = 15000;
        k.more(5);
        assertEquals(List.of("Leben", "voll", "Nacht"), k.game.said);
    }

    @Test
    public void chatCommandIsCaughtOnlyWhileRunning() {
        k.script(k.b("event.chat", "text", ".los"), k.b("act.say", "text", "ok"));
        assertFalse(k.engine.onChat(".los"));
        k.run(2);
        assertTrue(k.engine.onChat(" .LOS "));
        assertFalse(k.engine.onChat("hallo"));
        k.more(2);
        assertEquals(List.of("ok"), k.game.said);
    }

    @Test
    public void ownBlockGetsItsParameters() {
        Proc proc = k.project.addProc("Doppelt");
        proc.params.add(new Proc.Param("zahl", false));
        proc.params.add(new Proc.Param("laut", true));
        Block define = k.b("own.define");
        define.proc = proc;
        Block arg = k.b("own.arg", "name", "zahl");
        Block loud = k.b("own.argbool", "name", "laut");
        define.setNext(Kit.chain(k.b("var.change", "v", "sum", "x", k.b("op.mul", "a", arg, "b", 2)),
                k.in(k.b("ctl.if", "c", loud), k.b("act.say", "text", "laut"))));
        k.project.scripts.add(define);
        k.start(k.project.createCall(proc).with("zahl", "5"),
                k.project.createCall(proc).with("zahl", "10").with("laut", k.b("op.true"))).run(20);
        assertEquals(30, num("sum"), 0);
        assertEquals(List.of("laut"), k.game.said);
    }

    @Test
    public void returnLeavesOwnBlockEvenFromALoop() {
        Proc proc = k.project.addProc("Raus");
        Block define = k.b("own.define");
        define.proc = proc;
        define.setNext(k.in(k.b("ctl.forever"), k.b("var.change", "v", "a"), k.b("own.return")));
        k.project.scripts.add(define);
        k.start(k.project.createCall(proc), k.b("act.say", "text", "zurück")).run(20);
        assertEquals(1, num("a"), 0);
        assertEquals(List.of("zurück"), k.game.said);
    }

    @Test
    public void endlessRecursionIsReported() {
        Proc proc = k.project.addProc("Ich");
        Block define = k.b("own.define");
        define.proc = proc;
        define.setNext(k.project.createCall(proc));
        k.project.scripts.add(define);
        k.start(k.project.createCall(proc)).run(20);
        assertEquals("Ein eigener Block ruft sich zu oft selbst auf.", k.error());
    }

    @Test
    public void errorsNameTheExactBlock() {
        Block div = k.b("op.div", "a", 1, "b", 0);
        k.start(k.b("var.set", "v", "a", "x", k.b("op.add", "a", 1, "b", div))).run(5);
        assertEquals("Durch 0 kann man nicht teilen.", k.error());
        assertEquals(div.id, k.engine.notice().blockId());
        assertEquals(Engine.State.IDLE, k.engine.state());
    }

    @Test
    public void stopReleasesEveryKey() {
        k.start(k.b("move.sneak", "on", "on"), k.b("move.keep", "dir", "forward"), k.b("ctl.wait", "n", 60)).run(10);
        assertTrue(k.game.pressed.contains(Key.FORWARD));
        assertTrue(k.game.pressed.contains(Key.SNEAK));
        k.engine.stop(Txt.same("Not-Aus"));
        assertTrue(k.game.pressed.isEmpty());
        assertEquals("Not-Aus", k.engine.notice().text().de());
    }

    @Test
    public void deathStopsTheMacro() {
        k.start(k.b("move.keep", "dir", "forward"), k.b("ctl.wait", "n", 60)).run(10);
        k.game.alive = false;
        k.more(5);
        assertEquals(Engine.State.IDLE, k.engine.state());
        assertTrue(k.game.pressed.isEmpty());
        assertNotNull(k.engine.notice());
    }

    @Test
    public void pauseFreezesAndResumeContinues() {
        k.start(k.b("ctl.wait", "n", 1), k.b("act.say", "text", "fertig")).run(10);
        k.engine.pause();
        for (int i = 0; i < 100; i++) {
            k.engine.tick();
        }
        assertTrue(k.game.said.isEmpty());
        k.engine.resume();
        k.more(20);
        assertEquals(1, k.game.said.size());
    }

    @Test
    public void singleStepRunsOneBlock() {
        Block second = k.b("var.change", "v", "a");
        k.start(k.b("var.change", "v", "a"), second, k.b("ctl.wait", "n", 1), k.b("var.change", "v", "a"));
        k.engine.step(k.project);
        k.engine.tick();
        assertEquals(1, num("a"), 0);
        assertEquals(Engine.State.PAUSED, k.engine.state());
        assertTrue("der nächste Block ist markiert", k.engine.active(second.id));
        k.engine.step(k.project);
        k.engine.tick();
        assertEquals(2, num("a"), 0);
        k.engine.step(k.project);
        for (int i = 0; i < 25; i++) {
            k.engine.tick();
        }
        assertEquals("warte zählt als ein Schritt", 2, num("a"), 0);
        assertEquals(Engine.State.PAUSED, k.engine.state());
    }

    @Test
    public void startWithoutStartBlockExplainsWhatIsMissing() {
        k.script(k.b("act.say", "text", "x")).run(5);
        assertNotNull(k.error());
        k.engine.startAt(k.project, k.project.scripts.get(0).id);
        k.more(3);
        assertEquals("ein einzelner Stapel lässt sich trotzdem testen", 1, k.game.said.size());
    }

    @Test
    public void editingWhileRunningDoesNotTouchTheRunningCopy() {
        Block say = k.b("act.say", "text", "alt");
        k.start(k.b("ctl.wait", "n", 0.2), say).run(1);
        say.with("text", "neu");
        k.more(10);
        assertEquals(List.of("alt"), k.game.said);
    }

    @Test
    public void listsWork() {
        k.start(k.b("list.add", "l", "L", "x", "a"), k.b("list.add", "l", "L", "x", "b"), k.b("list.add", "l", "L", "x", "c"),
                k.b("list.remove", "l", "L", "i", 1), k.b("list.put", "l", "L", "i", 2, "x", "z"),
                k.b("var.set", "v", "size", "x", k.b("list.size", "l", "L")),
                k.b("var.set", "v", "item", "x", k.b("list.item", "l", "L", "i", 2)),
                k.b("var.set", "v", "none", "x", k.b("list.item", "l", "L", "i", 9)),
                k.b("var.set", "v", "index", "x", k.b("list.index", "l", "L", "x", "Z"))).run(20);
        assertEquals(2, num("size"), 0);
        assertEquals("z", k.engine.var("item"));
        assertEquals("", k.engine.var("none"));
        assertEquals(2, num("index"), 0);
        assertNull(k.error());
    }

    @Test
    public void valuesFollowScratchRules() {
        assertEquals(0.5, Values.num("0,5"), 0);
        assertEquals("0.3", Values.str(0.1 + 0.2));
        assertEquals("3", Values.str(3.0));
        assertEquals(0, Values.num("Hallo"), 0);
        assertTrue(Values.eq("10", 10.0));
        assertTrue(Values.eq("minecraft:Stone", "stone"));
        assertTrue(Values.cmp("9", "10") < 0);
        assertTrue(Values.bool("wahr"));
        assertFalse(Values.bool("falsch"));
        assertFalse(Values.bool(""));
    }

    @Test
    public void everyBlockSurvivesBeingRunWithDefaults() {
        for (var def : de.blockmakro.core.lib.Library.all()) {
            if (def.op.startsWith("own.")) {
                continue;
            }
            Kit t = new Kit();
            Block b = t.project.create(def);
            if (def.isReporter()) {
                t.start(t.b("var.set", "v", "x", "x", b));
            } else if (def.shape == de.blockmakro.core.model.Shape.HAT) {
                b.setNext(t.b("var.change", "v", "x"));
                t.script(b);
            } else {
                t.start(b);
            }
            t.run(200);
            String error = t.error();
            assertFalse(def.op + ": " + error, error != null && error.contains("Unerwarteter"));
        }
    }
}
