package com.example.bdMetro.services;

import com.example.bdMetro.entity.PdfMensual;
import com.example.bdMetro.repository.PdfMensualRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PdfMensualServiceTest {

    private final PdfMensualRepository repo = mock(PdfMensualRepository.class);
    private final PdfMensualService service = new PdfMensualService();
    private final Map<String, PdfMensual> store = new HashMap<>();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "repository", repo);
        when(repo.findById(anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
        when(repo.save(any(PdfMensual.class))).thenAnswer(i -> {
            PdfMensual p = i.getArgument(0);
            store.put(p.getPais(), p);
            return p;
        });
        when(repo.findMetaByPais(anyString())).thenAnswer(i -> {
            PdfMensual p = store.get(i.<String>getArgument(0));
            if (p == null) return Optional.empty();
            PdfMensualRepository.Meta m = mock(PdfMensualRepository.Meta.class);
            when(m.getMes()).thenReturn(p.getMes());
            when(m.getAnio()).thenReturn(p.getAnio());
            when(m.getNombreArchivo()).thenReturn(p.getNombreArchivo());
            when(m.getTamano()).thenReturn(p.getTamano());
            when(m.getActualizadoEn()).thenReturn(p.getActualizadoEn());
            return Optional.of(m);
        });
    }

    private byte[] pdf() {
        return "%PDF-1.4\ncontenido".getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    void savesAndReportsMetadata() {
        Map<String, Object> meta = service.guardar("ar", pdf(), "Valor Vivienda.pdf", 12, 2026);
        assertEquals(true, meta.get("existe"));
        assertEquals("Diciembre 2026", meta.get("etiqueta"));
        assertEquals("Valor Vivienda.pdf", meta.get("nombreArchivo"));
        assertEquals(false, service.metadatos("uy").get("existe"));
    }

    @Test
    void replacingKeepsOneRecordPerCountry() {
        service.guardar("AR", pdf(), "a.pdf", 11, 2026);
        service.guardar("Argentina", pdf(), "b.pdf", 12, 2026);
        assertEquals(1, store.size());
        assertEquals("b.pdf", store.get("AR").getNombreArchivo());
    }

    @Test
    void rejectsNonPdfContentEvenWithPdfName() {
        byte[] fake = "<html>no soy pdf</html>".getBytes(StandardCharsets.US_ASCII);
        assertThrows(IllegalArgumentException.class, () -> service.guardar("ar", fake, "x.pdf", 1, 2026));
        assertThrows(IllegalArgumentException.class, () -> service.guardar("ar", new byte[0], "x.pdf", 1, 2026));
        assertTrue(store.isEmpty());
    }

    @Test
    void rejectsOversizeAndInvalidDates() {
        byte[] big = new byte[(int) PdfMensualService.MAX_BYTES + 1];
        System.arraycopy(pdf(), 0, big, 0, 8);
        assertThrows(IllegalArgumentException.class, () -> service.guardar("ar", big, "x.pdf", 1, 2026));
        assertThrows(IllegalArgumentException.class, () -> service.guardar("ar", pdf(), "x.pdf", 13, 2026));
        assertThrows(IllegalArgumentException.class, () -> service.guardar("ar", pdf(), "x.pdf", 0, 2026));
        assertThrows(IllegalArgumentException.class, () -> service.guardar("ar", pdf(), "x.pdf", 5, 1999));
    }

    @Test
    void sanitizesFileName() {
        service.guardar("ar", pdf(), "../../etc/pa<s>swd", 5, 2026);
        String name = store.get("AR").getNombreArchivo();
        assertFalse(name.contains("/") || name.contains("<") || name.contains(".."));
        assertTrue(name.endsWith(".pdf"));
    }

    @Test
    void deleteRemovesIt() {
        service.guardar("ar", pdf(), "a.pdf", 5, 2026);
        doAnswer(i -> store.remove(i.<String>getArgument(0))).when(repo).deleteById(anyString());
        service.borrar("ar");
        assertEquals(false, service.metadatos("ar").get("existe"));
    }

    @Test
    void consecutiveUploadsChangeTheVersionStamp() throws Exception {
        service.guardar("ar", pdf(), "a.pdf", 11, 2026);
        String first = service.metadatos("ar").get("actualizadoEn").toString();
        Thread.sleep(5);
        service.guardar("ar", pdf(), "b.pdf", 12, 2026);
        assertNotEquals(first, service.metadatos("ar").get("actualizadoEn").toString());
    }

    @Test
    void fileEndpointIsNeverCached() {
        service.guardar("ar", pdf(), "a.pdf", 11, 2026);
        com.example.bdMetro.controller.AdminPanelController c = new com.example.bdMetro.controller.AdminPanelController();
        ReflectionTestUtils.setField(c, "pdfMensualService", service);
        var r = c.getPdfMensualArchivo("ar");
        assertEquals(200, r.getStatusCode().value());
        assertTrue(r.getHeaders().getCacheControl().contains("no-store"));
        assertNotNull(r.getHeaders().getETag());
    }
}
