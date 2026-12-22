package de.blockmakro.core.run;

/** Was nach einem Befehl als Nächstes passiert. */
public enum Flow {
    /** Weiter mit dem Block darunter. */
    NEXT,
    /** Ersten Zweig ausführen, danach denselben Block noch einmal fragen. */
    BRANCH_0,
    BRANCH_1,
    /** Eine Handlung läuft, siehe {@link Task}. */
    TASK,
    /** Im nächsten Tick denselben Block noch einmal fragen. */
    WAIT,
    /** Eigenen Block aufrufen. */
    CALL,
    BREAK, CONTINUE, RETURN, STOP_SCRIPT, STOP_OTHERS, STOP_ALL
}
