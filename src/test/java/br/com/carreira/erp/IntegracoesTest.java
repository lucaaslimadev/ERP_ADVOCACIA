package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Date;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.text.PDFTextStripper;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;

class IntegracoesTest {
    @Test
    void geraPdfComAcentosEQuebraDePagina() throws Exception {
        String text = "CONTRATO DE HONORÁRIOS\n\n" + "Cláusula com ç, ã, é, º e “aspas”. ".repeat(400);
        byte[] pdf = Pdfs.fromText("Contrato", text);
        assertTrue(Pdfs.isPdf(pdf));
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertTrue(doc.getNumberOfPages() > 1);
            String extracted = new PDFTextStripper().getText(doc);
            assertTrue(extracted.contains("CONTRATO DE HONORÁRIOS"));
            assertTrue(extracted.contains("ç, ã, é, º"));
        }
    }

    @Test
    void assinaComCertificadoA1EAAssinaturaConfere() throws Exception {
        char[] password = "senha-de-teste".toCharArray();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        X500Name subject = new X500Name("CN=ADVOGADO DE TESTE:12345678909, O=ICP-Brasil, C=BR");
        X509CertificateHolder holder = new JcaX509v3CertificateBuilder(subject, BigInteger.ONE,
            new Date(System.currentTimeMillis() - 60_000), new Date(System.currentTimeMillis() + 86_400_000L), subject, pair.getPublic())
            .build(new JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate()));
        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(holder);
        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setKeyEntry("advogado", pair.getPrivate(), password, new X509Certificate[] {cert});
        ByteArrayOutputStream pfx = new ByteArrayOutputStream();
        store.store(pfx, password);

        byte[] original = Pdfs.fromText("Petição", "PETIÇÃO INICIAL\n\nTexto da peça.");
        Pdfs.Signed signed = Pdfs.signA1(original, pfx.toByteArray(), password, "Petição", "Botucatu");
        assertEquals("ADVOGADO DE TESTE:12345678909", signed.signer());
        assertEquals("12345678909", signed.document());

        try (PDDocument doc = Loader.loadPDF(signed.pdf())) {
            PDSignature signature = doc.getLastSignatureDictionary();
            assertNotNull(signature);
            byte[] content = signature.getSignedContent(signed.pdf());
            CMSSignedData cms = new CMSSignedData(new CMSProcessableByteArray(content), signature.getContents(signed.pdf()));
            SignerInformation signer = cms.getSignerInfos().getSigners().iterator().next();
            assertTrue(signer.verify(new JcaSimpleSignerInfoVerifierBuilder().build(cert)));
        }

        var wrong = assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> Pdfs.signA1(original, pfx.toByteArray(), "errada".toCharArray(), "", ""));
        assertTrue(wrong.getReason().contains("senha"));
    }

    @Test
    void telefonesDoWhatsApp() {
        assertEquals("5514999990000", WhatsApp.phone("(14) 99999-0000"));
        assertEquals("5514999990000", WhatsApp.phone("+55 14 99999-0000"));
        assertEquals("551432210000", WhatsApp.phone("14 3221-0000"));
        assertEquals("", WhatsApp.phone("9999-0000"));
        // A Meta pode mandar o número sem o nono dígito.
        assertEquals(WhatsApp.key("5514999990000"), WhatsApp.key("551499990000"));
        assertEquals(WhatsApp.key("(14) 99999-0000"), WhatsApp.key("5514999990000"));
    }

    @Test
    void horasFormatadas() {
        assertEquals("2h15", Timesheet.hours(135));
        assertEquals("1h", Timesheet.hours(60));
        assertEquals("0h05", Timesheet.hours(5));
    }
}
