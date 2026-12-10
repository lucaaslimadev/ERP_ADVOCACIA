package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SegurancaTest {
    // Vetor oficial da RFC 6238 (segredo "12345678901234567890" em Base32).
    private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    @Test
    void totpConfereComARfc() {
        assertEquals("287082", Totp.code(RFC_SECRET, 59 / 30));
        assertEquals("081804", Totp.code(RFC_SECRET, 1111111109L / 30));
        assertTrue(Totp.verify(RFC_SECRET, "287082", Instant.ofEpochSecond(59)));
        assertTrue(Totp.verify(RFC_SECRET, "287 082", Instant.ofEpochSecond(80)), "tolera 30 s de diferença");
        assertFalse(Totp.verify(RFC_SECRET, "287082", Instant.ofEpochSecond(200)));
        assertFalse(Totp.verify(RFC_SECRET, "abc", Instant.ofEpochSecond(59)));
    }

    @Test
    void segredoNovoFuncionaNoAutenticador() {
        String secret = Totp.newSecret();
        assertEquals(32, secret.length());
        Instant now = Instant.now();
        assertTrue(Totp.verify(secret, Totp.code(secret, now.getEpochSecond() / 30), now));
        assertTrue(Totp.uri("Escritório", "a@b.c", secret).startsWith("otpauth://totp/"));
        assertTrue(Totp.qrDataUrl("teste").startsWith("data:image/svg+xml;base64,"));
    }

    @Test
    void cpfECnpj() {
        assertTrue(People.validCpf("52998224725"));
        assertFalse(People.validCpf("52998224726"));
        assertFalse(People.validCpf("11111111111"));
        assertTrue(People.validCnpj("11222333000181"));
        assertFalse(People.validCnpj("11222333000182"));
        assertEquals("52998224725", People.document("529.982.247-25", "PF"));
        assertEquals("", People.document("", "PF"));
        assertThrows(RuntimeException.class, () -> People.document("11.222.333/0001-81", "PF"));
    }
}
