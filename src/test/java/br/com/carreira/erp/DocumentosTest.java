package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class DocumentosTest extends ApiTest {
    @Test
    void uploadEDownloadEmPedacosDevolvemOMesmoArquivo() throws Exception {  // D2
        User lawyer = newUser("JURIDICO");
        long caseId = newCase(newClient(lawyer.id()), lawyer.id(), null);
        byte[] file = new byte[3 * Documents.CHUNK + 12345];
        new Random(42).nextBytes(file);
        var upload = MockMvcRequestBuilders.multipart("/api/cases/" + caseId + "/documents")
            .file(new MockMultipartFile("file", "peticao.pdf", "application/pdf", file));
        mvc.perform(as(lawyer, upload))
            .andExpect(r -> assertEquals(200, r.getResponse().getStatus()));
        long doc = db.sql("select id from documents where case_id=?").param(caseId).query(Long.class).single();
        MvcResult started = mvc.perform(as(lawyer, MockMvcRequestBuilders.get("/api/documents/" + doc + "/download"))).andReturn();
        MvcResult done = mvc.perform(MockMvcRequestBuilders.asyncDispatch(started)).andReturn();
        assertEquals(200, done.getResponse().getStatus());
        assertArrayEquals(file, done.getResponse().getContentAsByteArray());
        assertEquals(String.valueOf(file.length), done.getResponse().getHeader("Content-Length"));
        assertEquals(404, status(newUser("JURIDICO"), "GET", "/api/documents/" + doc + "/download", null));
    }
}
