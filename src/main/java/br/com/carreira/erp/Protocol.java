package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.io.IOException;
import java.security.Principal;
import java.util.Arrays;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Preparação do protocolo: peças em PDF a partir dos modelos e assinatura digital ICP-Brasil com o certificado A1
 * do advogado. O protocolo em si é feito no portal do tribunal (PJe, e-SAJ, eproc), que não têm API aberta para isso.
 */
@RestController
@RequestMapping("/api")
class Protocol {
    private final Store store;

    Protocol(Store store) {
        this.store = store;
    }

    record Piece(String title, String text) {}

    @PostMapping("/cases/{id}/pdf")
    @Transactional
    Map<String, Long> savePdf(Principal principal, @PathVariable long id, @RequestBody Piece input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        store.accessibleCase(a, id);
        String title = required(input.title(), 170).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").strip();
        byte[] pdf = Pdfs.fromText(title, required(input.text(), 200_000));
        long document = store.insert("insert into documents(case_id,name,mime_type,shared) values(?,?,?,false)",
            id, title + ".pdf", MediaType.APPLICATION_PDF_VALUE);
        store.write("insert into document_versions(document_id,version,payload) values(?,1,?)", document, pdf);
        store.audit(a, "PDF gerado a partir de modelo", "Documento", document);
        return Map.of("id", document);
    }

    /** Assina a última versão do documento (PDF) e grava como nova versão. Certificado e senha não são guardados. */
    @PostMapping("/documents/{id}/assinar-a1")
    @Transactional
    Map<String, String> signA1(Principal principal, @PathVariable long id, @RequestParam MultipartFile certificado,
                               @RequestParam String senha, @RequestParam(defaultValue = "") String motivo) throws IOException {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        Map<String, Object> doc = store.row("select case_id,name from documents where id=? for update", id);
        store.accessibleCase(a, ((Number) doc.get("case_id")).longValue());
        if (certificado.isEmpty() || certificado.getSize() > 64 * 1024) throw bad("Envie o arquivo do certificado A1 (.pfx ou .p12).");
        byte[] pdf = (byte[]) store.row("""
            select payload from document_versions where document_id=? order by version desc limit 1
            """, id).get("payload");
        if (!Pdfs.isPdf(pdf)) throw bad("A assinatura com certificado é feita em PDF. Gere ou anexe o documento em PDF.");
        char[] password = senha.toCharArray();
        Pdfs.Signed signed;
        try {
            signed = Pdfs.signA1(pdf, certificado.getBytes(), password,
                optional(motivo, 120).isEmpty() ? "Assinatura do advogado" : optional(motivo, 120), "Brasil");
        } finally {
            Arrays.fill(password, '\0');
        }
        store.write("""
            insert into document_versions(document_id,version,payload)
            select ?,coalesce(max(version),0)+1,? from document_versions where document_id=?
            """, id, signed.pdf(), id);
        store.write("update documents set shared=false, mime_type=? where id=?", MediaType.APPLICATION_PDF_VALUE, id);
        store.audit(a, "Documento assinado com certificado digital (" + Mail.limit(signed.signer(), 120) + ")", "Documento", id);
        return Map.of("signer", signed.signer());
    }
}
