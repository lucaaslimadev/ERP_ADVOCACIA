package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
class Documents {
    private final Store store;

    Documents(Store store) {
        this.store = store;
    }

    @PostMapping("/cases/{caseId}/documents")
    @Transactional
    void upload(Principal principal, @PathVariable long caseId, @RequestParam MultipartFile file,
                @RequestParam(defaultValue = "false") boolean shared) throws IOException {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        store.accessibleCase(a, caseId);
        byte[] bytes = bytes(file);
        String name = required(file.getOriginalFilename(), 180).replace('\\', '/');
        name = required(name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", ""), 180);
        long id = store.insert("insert into documents(case_id,name,mime_type,shared) values(?,?,?,?)",
            caseId, name, MediaType.APPLICATION_OCTET_STREAM_VALUE, shared);
        store.write("insert into document_versions(document_id,version,payload) values(?,1,?)", id, bytes);
        store.audit(a, "Documento anexado", "Documento", id);
    }

    @PostMapping("/documents/{id}/versions")
    @Transactional
    void version(Principal principal, @PathVariable long id, @RequestParam MultipartFile file) throws IOException {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        Map<String, Object> doc = store.row("select case_id,name from documents where id=? for update", id);
        store.accessibleCase(a, ((Number) doc.get("case_id")).longValue());
        byte[] bytes = bytes(file);
        store.write("""
            insert into document_versions(document_id,version,payload)
            select ?,coalesce(max(version),0)+1,? from document_versions where document_id=?
            """, id, bytes, id);
        store.write("update documents set shared=false where id=?", id);
        store.audit(a, "Nova versão anexada", "Documento", id);
    }

    record Sharing(boolean shared) {}

    @PutMapping("/documents/{id}/sharing")
    @Transactional
    void sharing(Principal principal, @PathVariable long id, @RequestBody Sharing input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        Map<String, Object> doc = store.row("select case_id from documents where id=? for update", id);
        store.accessibleCase(a, ((Number) doc.get("case_id")).longValue());
        store.write("update documents set shared=? where id=?", input.shared(), id);
        store.audit(a, input.shared() ? "Documento compartilhado" : "Compartilhamento revogado", "Documento", id);
    }

    @GetMapping("/documents/{id}/download")
    ResponseEntity<byte[]> download(Principal principal, @PathVariable long id,
                                    @RequestParam(required = false) Integer version) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO", "CLIENTE");
        if (a.is("CLIENTE") && version != null) throw bad("Somente a versão publicada está disponível.");
        Map<String, Object> row = store.row("""
            select d.name,v.payload from documents d
            join cases c on c.id=d.case_id join document_versions v on v.document_id=d.id
            where d.id=? and (
                ? or (? and c.owner_id=?) or (? and c.client_id=? and c.shared and d.shared)
            ) and (cast(? as integer) is null or v.version=?) order by v.version desc limit 1
            """, id, a.is("ADMIN"), a.is("JURIDICO"), a.id(), a.is("CLIENTE"), a.clientId(), version, version);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename((String) row.get("name"), StandardCharsets.UTF_8).build().toString())
            .body((byte[]) row.get("payload"));
    }

    private byte[] bytes(MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) throw bad("Envie um arquivo entre 1 byte e 10 MB.");
        return file.getBytes();
    }
}
