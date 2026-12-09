package com.pnc.masters.ncmaster;

import com.pnc.masters.ncmaster.api.NcMasterNotFoundException;
import com.pnc.masters.ncmaster.api.NcMasterValidationException;
import com.pnc.masters.ncmaster.api.NcMasterRequest;
import com.pnc.masters.ncmaster.api.NcNumberExistsException;
import com.pnc.masters.quote.Quote;
import com.pnc.masters.quote.QuoteRepository;
import com.pnc.masters.revchange.RevChangeRequestRepository;
import com.pnc.masters.security.AppUser;
import com.pnc.masters.security.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NcMasterServiceTest {

    @Mock private NcMasterRepository ncMasterRepository;
    @Mock private PcbaNoteRepository pcbaNoteRepository;
    @Mock private AppUserRepository userRepository;
    @Mock private QuoteRepository quoteRepository;
    @Mock private RevChangeRequestRepository revChangeRequests;
    @Mock private NcMasterHistoryRepository historyRepository;

    @InjectMocks
    private NcMasterService service;

    @Test
    void createStoresUppercaseNumberAndCreator() {
        AppUser user = new AppUser();
        user.setUserId(7L);
        user.setDisplayName("Ada Lovelace");
        when(ncMasterRepository.existsByNcNumberIgnoreCase("NC-100")).thenReturn(false);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(ncMasterRepository.save(any(NcMaster.class))).thenAnswer(invocation -> {
            NcMaster saved = invocation.getArgument(0);
            saved.setNcId(1L);
            return saved;
        });
        when(pcbaNoteRepository.findByPcbaPartNumberIgnoreCase("PCBA-1")).thenReturn(Optional.empty());

        var response = service.create(new NcMasterRequest(
                " nc-100 ",
                "PCB-1",
                "A",
                "PCBA-1",
                "B",
                "notes",
                "nc alert",
                null
        ), 7L);

        assertThat(response.ncNumber()).isEqualTo("NC-100");
        assertThat(response.createdBy()).isEqualTo("Ada Lovelace");
        assertThat(response.createdByUserId()).isEqualTo(7L);
        assertThat(response.pcbPartNumber()).isEqualTo("PCB-1");
        verify(pcbaNoteRepository, never()).save(any());
    }

    @Test
    void createWritesPcbaNotesOnlyWhenTheFormSendsThem() {
        when(ncMasterRepository.existsByNcNumberIgnoreCase("NC-100")).thenReturn(false);
        when(userRepository.findById(7L)).thenReturn(Optional.empty());
        when(ncMasterRepository.save(any(NcMaster.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(pcbaNoteRepository.findByPcbaPartNumberIgnoreCase("PCBA-9")).thenReturn(Optional.empty());
        when(pcbaNoteRepository.save(any(PcbaNote.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(new NcMasterRequest(
                "NC-100", null, null, "PCBA-9", null, null, null, "  watch the polarity  "
        ), 7L);

        ArgumentCaptor<PcbaNote> saved = ArgumentCaptor.forClass(PcbaNote.class);
        verify(pcbaNoteRepository).save(saved.capture());
        assertThat(saved.getValue().getPcbaPartNumber()).isEqualTo("PCBA-9");
        assertThat(saved.getValue().getPcbaNotes()).isEqualTo("watch the polarity");
        assertThat(response.pcbaNotes()).isEqualTo("watch the polarity");
    }

    @Test
    void createKeepsSpacesInThePcbaPartNumber() {
        when(ncMasterRepository.existsByNcNumberIgnoreCase("NC-100")).thenReturn(false);
        when(userRepository.findById(1L)).thenReturn(Optional.empty());
        when(ncMasterRepository.save(any(NcMaster.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(pcbaNoteRepository.findByPcbaPartNumberIgnoreCase("PCBA 1 / REV A")).thenReturn(Optional.empty());

        var response = service.create(
                new NcMasterRequest("NC-100", null, null, "PCBA 1 / REV A", null, null, null, null),
                1L
        );

        assertThat(response.pcbaPartNumber()).isEqualTo("PCBA 1 / REV A");
    }

    @Test
    void createRejectsDuplicateNumber() {
        when(ncMasterRepository.existsByNcNumberIgnoreCase("NC-100")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                new NcMasterRequest("NC-100", null, null, null, null, null, null, null),
                1L
        )).isInstanceOf(NcNumberExistsException.class);
    }

    @Test
    void checkNcNumberNormalizesBeforeLookup() {
        when(ncMasterRepository.existsByNcNumberIgnoreCase("NC-100")).thenReturn(true);

        var response = service.checkNcNumber(" nc-100 ", null);

        assertThat(response.ncNumber()).isEqualTo("NC-100");
        assertThat(response.exists()).isTrue();
    }

    @Test
    void checkNcNumberIgnoresTheRecordBeingEdited() {
        when(ncMasterRepository.existsByNcNumberIgnoreCaseAndNcIdNot("NC-200", 2L)).thenReturn(false);

        var response = service.checkNcNumber("NC-200", 2L);

        assertThat(response.exists()).isFalse();
    }

    @Test
    void checkNcNumberTreatsBlankAsAvailable() {
        var response = service.checkNcNumber("   ", null);

        assertThat(response.exists()).isFalse();
    }

    @Test
    void updateKeepsPartFieldsWhenTheNcIsOnAQuote() {
        NcMaster existing = new NcMaster();
        existing.setNcId(2L);
        existing.setNcNumber("NC-200");
        existing.setPcbPartNumber("PCB-1");
        existing.setPcbRev("A");
        existing.setPcbaPartNumber("PCBA-1");
        existing.setPcbaRev("B");
        when(ncMasterRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(ncMasterRepository.existsByNcNumberIgnoreCaseAndNcIdNot("NC-200", 2L)).thenReturn(false);
        when(quoteRepository.countActiveByNcIdOrNumbers(eq(2L), any())).thenReturn(1L);
        when(ncMasterRepository.save(any(NcMaster.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(pcbaNoteRepository.findByPcbaPartNumberIgnoreCase("PCBA-1")).thenReturn(Optional.empty());

        var response = service.update(2L, new NcMasterRequest(
                "NC-200", "PCB-9", "Z", "PCBA-9", "Y", "still editable", null, null
        ), 7L);

        assertThat(response.pcbPartNumber()).isEqualTo("PCB-1");
        assertThat(response.pcbRev()).isEqualTo("A");
        assertThat(response.pcbaPartNumber()).isEqualTo("PCBA-1");
        assertThat(response.pcbaRev()).isEqualTo("B");
        assertThat(response.notes()).isEqualTo("still editable");
    }

    @Test
    void updateStoresOldAndNewValuesForEachChangedField() {
        NcMaster existing = new NcMaster();
        existing.setNcId(2L);
        existing.setNcNumber("NC-200");
        existing.setNotes("keep");
        existing.setNcAlert("old alert");
        when(ncMasterRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(ncMasterRepository.existsByNcNumberIgnoreCaseAndNcIdNot("NC-200", 2L)).thenReturn(false);
        when(quoteRepository.countActiveByNcIdOrNumbers(eq(2L), any())).thenReturn(0L);
        when(ncMasterRepository.save(any(NcMaster.class))).thenAnswer(invocation -> invocation.getArgument(0));
        AppUser user = new AppUser();
        user.setUserId(7L);
        user.setDisplayName("Ada Lovelace");
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        service.update(2L, new NcMasterRequest(
                "NC-200", "PCB-9", null, null, null, "keep", "new alert", null
        ), 7L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<NcMasterHistory>> saved = ArgumentCaptor.forClass(List.class);
        verify(historyRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(2);
        assertThat(saved.getValue()).anySatisfy(row -> {
            assertThat(row.getFieldName()).isEqualTo("PCB Part Number");
            assertThat(row.getOldValue()).isNull();
            assertThat(row.getNewValue()).isEqualTo("PCB-9");
            assertThat(row.getChangedByName()).isEqualTo("Ada Lovelace");
            assertThat(row.getChangedByUserId()).isEqualTo(7L);
        });
        assertThat(saved.getValue()).anySatisfy(row -> {
            assertThat(row.getFieldName()).isEqualTo("NC Alert");
            assertThat(row.getOldValue()).isEqualTo("old alert");
            assertThat(row.getNewValue()).isEqualTo("new alert");
        });
    }

    @Test
    void updateRejectsDuplicateNumber() {
        NcMaster existing = new NcMaster();
        existing.setNcId(2L);
        existing.setNcNumber("NC-200");
        when(ncMasterRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(ncMasterRepository.existsByNcNumberIgnoreCaseAndNcIdNot("NC-100", 2L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(
                2L,
                new NcMasterRequest("nc-100", null, null, null, null, null, null, null),
                7L
        )).isInstanceOf(NcNumberExistsException.class);
    }

    @Test
    void findByNumberReturnsThatRecord() {
        NcMaster record = new NcMaster();
        record.setNcId(4L);
        record.setNcNumber("NC-100");
        record.setPcbaPartNumber("PCBA-1");
        record.setNotes("keep the rev");
        record.setCreatedBy("Ada");
        when(ncMasterRepository.findByNcNumberIgnoreCase("NC-100")).thenReturn(Optional.of(record));
        PcbaNote note = new PcbaNote();
        note.setPcbaNotes("watch the pads");
        when(pcbaNoteRepository.findByPcbaPartNumberIgnoreCase("PCBA-1")).thenReturn(Optional.of(note));
        when(quoteRepository.countActiveByNcIdOrNumbers(eq(4L), any())).thenReturn(2L);

        var response = service.findByNumber(" nc-100 ");

        assertThat(response.ncId()).isEqualTo(4L);
        assertThat(response.ncNumber()).isEqualTo("NC-100");
        assertThat(response.notes()).isEqualTo("keep the rev");
        assertThat(response.pcbaNotes()).isEqualTo("watch the pads");
        assertThat(response.quoteCount()).isEqualTo(2);
        verify(ncMasterRepository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void quotesReturnsActiveRowsForThatNc() {
        NcMaster record = new NcMaster();
        record.setNcId(4L);
        record.setNcNumber("58886");
        when(ncMasterRepository.findById(4L)).thenReturn(Optional.of(record));
        Quote quote = new Quote();
        quote.setQid(12L);
        quote.setQuoteNumber("2026NC-100");
        quote.setStatus("Open");
        quote.setCustomerName("Acme");
        quote.setCreateDate(LocalDate.of(2026, 9, 2));
        when(quoteRepository.findActiveByNcIdOrNumbers(eq(4L), any())).thenReturn(List.of(quote));

        var quotes = service.quotes(4L);

        assertThat(quotes).hasSize(1);
        assertThat(quotes.get(0).qid()).isEqualTo(12L);
        assertThat(quotes.get(0).quoteNumber()).isEqualTo("2026NC-100");
        assertThat(quotes.get(0).status()).isEqualTo("Open");
        assertThat(quotes.get(0).customerName()).isEqualTo("Acme");
        assertThat(quotes.get(0).createDate()).isEqualTo(LocalDate.of(2026, 9, 2));
        ArgumentCaptor<Collection<String>> keys = collectionCaptor();
        verify(quoteRepository).findActiveByNcIdOrNumbers(eq(4L), keys.capture());
        assertThat(keys.getValue()).containsExactlyInAnyOrder("58886", "58886a");
    }

    @Test
    void findAllCountsAQuoteStoredWithOrWithoutTrailingA() {
        NcMaster plain = nc("58886", 1L, "PCB-1", "A");
        NcMaster suffixed = nc("58886A", 2L, "PCB-1", "B");
        when(ncMasterRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(plain, suffixed));
        when(quoteRepository.findActiveNcLinks()).thenReturn(List.<Object[]>of(
                new Object[] { null, "58886a" },
                new Object[] { 1L, "58886" }
        ));

        var rows = service.findAll();

        assertThat(rows).extracting(row -> row.ncNumber()).containsExactly("58886", "58886A");
        assertThat(rows).extracting(row -> row.quoteCount()).containsExactly(2, 2);
    }

    @Test
    void quotesRejectsAnUnknownNc() {
        when(ncMasterRepository.findById(4L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.quotes(4L)).isInstanceOf(NcMasterNotFoundException.class);
    }

    @Test
    void similarKeepsTheClosestPartNumbersAndDropsAWeakMatch() {
        NcMaster exact = nc("NC-100", 1L, "PCB-1234", "A");
        NcMaster separators = nc("NC-200", 2L, "pcb 1234", "B");
        NcMaster near = nc("NC-300", 3L, "PCB1235", "C");
        NcMaster weak = nc("NC-400", 4L, "XYZ9999", "D");
        NcMaster self = nc("NC-500", 5L, "PCB-1234", "E");
        when(ncMasterRepository.findPartRows()).thenReturn(List.of(
                partRow(exact), partRow(separators), partRow(near), partRow(weak), partRow(self)));

        var matches = service.similar("pcb", "PCB-1234", 5L);

        assertThat(matches).extracting(match -> match.ncNumber()).containsExactly("NC-100", "NC-200", "NC-300");
        assertThat(matches.get(0).percent()).isEqualTo(100);
        assertThat(matches.get(1).percent()).isEqualTo(100);
        assertThat(matches.get(2).percent()).isEqualTo(86);
        assertThat(matches).noneMatch(match -> match.ncId().equals(5L));
        assertThat(matches).noneMatch(match -> match.percent() < PartNumberSimilarity.MIN_PERCENT);
    }

    @Test
    void similarIgnoresAShortQuery() {
        var matches = service.similar("pcba", "AB", null);

        assertThat(matches).isEmpty();
        verify(ncMasterRepository, never()).findPartRows();
    }

    @Test
    void similarRejectsAnUnknownField() {
        assertThatThrownBy(() -> service.similar("notes", "PCB-1234", null))
                .isInstanceOf(NcMasterValidationException.class);
    }

    @Test
    void findByNumberRejectsAnUnknownNumber() {
        when(ncMasterRepository.findByNcNumberIgnoreCase("NC-404")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByNumber("nc-404"))
                .isInstanceOf(NcMasterNotFoundException.class);
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Collection<String>> collectionCaptor() {
        return ArgumentCaptor.forClass(Collection.class);
    }

    private static Object[] partRow(NcMaster record) {
        return new Object[] {
                record.getNcId(),
                record.getNcNumber(),
                record.getPcbPartNumber(),
                record.getPcbRev(),
                record.getPcbaPartNumber(),
                record.getPcbaRev()
        };
    }

    private static NcMaster nc(String number, long id, String pcbPartNumber, String pcbRev) {
        NcMaster record = new NcMaster();
        record.setNcId(id);
        record.setNcNumber(number);
        record.setPcbPartNumber(pcbPartNumber);
        record.setPcbRev(pcbRev);
        return record;
    }
}
