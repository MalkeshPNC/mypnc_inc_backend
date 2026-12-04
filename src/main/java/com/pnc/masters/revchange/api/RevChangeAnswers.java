package com.pnc.masters.revchange.api;

public record RevChangeAnswers(
        String pcbCustomerChanged,
        String pcbGerber,
        String pcbSilkscreen,
        String pcbPenalization,
        String pcbDrawingNotes,
        String assyCustomerChanged,
        String assyBom,
        String assyAlt,
        String assyDrawing
) {
}
