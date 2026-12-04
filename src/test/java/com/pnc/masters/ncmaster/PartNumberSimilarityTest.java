package com.pnc.masters.ncmaster;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PartNumberSimilarityTest {

    @Test
    void equalCodesScoreOneHundred() {
        assertThat(PartNumberSimilarity.percent("PCB1234", "PCB1234")).isEqualTo(100);
    }

    @Test
    void separatorsAndCaseStillScoreOneHundred() {
        assertThat(PartNumberSimilarity.percent("PCB-1234", "pcb 1234")).isEqualTo(100);
        assertThat(PartNumberSimilarity.percent("PCBA/1.REV_A", "pcba 1 rev a")).isEqualTo(100);
    }

    @Test
    void oneCharacterDifferenceStaysAboveTheCutoff() {
        assertThat(PartNumberSimilarity.percent("PCB1234", "PCB1235")).isGreaterThanOrEqualTo(PartNumberSimilarity.MIN_PERCENT);
        assertThat(PartNumberSimilarity.percent("PCB1234", "PCB1235")).isEqualTo(86);
    }

    @Test
    void unrelatedCodesFallBelowTheCutoff() {
        assertThat(PartNumberSimilarity.percent("PCB1234", "XYZ9999")).isLessThan(PartNumberSimilarity.MIN_PERCENT);
    }

    @Test
    void aBlankSideScoresZero() {
        assertThat(PartNumberSimilarity.percent("PCB1234", "  - ")).isZero();
        assertThat(PartNumberSimilarity.percent(null, "PCB1234")).isZero();
    }
}
