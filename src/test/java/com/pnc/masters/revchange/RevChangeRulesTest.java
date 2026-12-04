package com.pnc.masters.revchange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RevChangeRulesTest {

    @Test
    void assignNewDoesNotUpdateTheQuote() {
        String pcb = "<strong>Assign New NC</strong> (Customer changed PCB Revision)";
        String assy = "<strong>Keep Same NC</strong> (Record the alternate part changes.)";

        assertTrue(RevChangeRules.assignNew(pcb, assy));
        assertFalse(RevChangeRules.keepSameQuote(pcb, assy));
    }

    @Test
    void keepSameOnBothSidesCanUpdateTheQuote() {
        String pcb = "<strong>Keep Same NC</strong> (Penalization change only)";
        String assy = "<strong>Keep Same NC</strong> (Record the alternate part changes.)";

        assertFalse(RevChangeRules.assignNew(pcb, assy));
        assertTrue(RevChangeRules.keepSameQuote(pcb, assy));
    }

    @Test
    void silkscreenDecisionDoesNotUpdateTheQuote() {
        String pcb = "<strong>Ravin / Lalo decide NC</strong> (Silkscreen changed.)";
        String assy = "<strong>Keep Same NC</strong> (Record the alternate part changes.)";

        assertFalse(RevChangeRules.assignNew(pcb, assy));
        assertFalse(RevChangeRules.keepSameQuote(pcb, assy));
    }
}
