package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named="AURUM_INTEGRATION_DB",matches="true")
class NfcCardDatabaseTest {
    @DynamicPropertySource
    static void nfcSecret(DynamicPropertyRegistry registry) {
        byte[] key=new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        registry.add("AURUM_NFC_HMAC_KEY",()->Base64.getEncoder().encodeToString(key));
    }
    @Autowired JdbcTemplate db;
    @Autowired WorkspaceService workspaces;
    @Autowired CardIssuerResolver issuers;
    @Autowired CardImageMatcher images;
    @Autowired MockMvc mvc;
    private final NfcPayloadValidator validator=new NfcPayloadValidator();
    private final ObjectMapper json=new ObjectMapper();
    private final CardFingerprintService fingerprints=new CardFingerprintService(testKey());

    @Test void previewConfirmRefreshRemoveAndWorkspaceIsolation() throws Exception {
        NfcCardService cards=new NfcCardService(db,workspaces,fingerprints,issuers,images);
        Jwt a=user("owner-a-"+UUID.randomUUID()), b=user("owner-b-"+UUID.randomUUID());
        var input=validator.preview(json.readTree(body("MOCK_AURUM","VISA","DEBIT",UUID.randomUUID().toString())));
        Map<String,Object> preview=cards.preview(a,input);
        UUID previewId=(UUID)preview.get("previewId");
        assertEquals("VERIFIED",preview.get("imageMatchType"));
        assertFalse(preview.containsKey("secureFingerprint"));
        assertFalse(preview.containsKey("tokenReference"));
        assertEquals(0,cards.list(a).size());
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ResponseStatusException.class,()->cards.confirm(b,previewId)).getStatusCode());
        Map<String,Object> saved=cards.confirm(a,previewId);
        UUID id=(UUID)saved.get("id");
        assertEquals("ACTIVE",saved.get("status"));
        assertEquals("•••• 4821",saved.get("maskedNumber"));
        assertFalse(saved.containsKey("tokenReference"));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->cards.confirm(a,previewId)).getStatusCode());
        var freshNonce=(com.fasterxml.jackson.databind.node.ObjectNode)json.readTree(body("MOCK_AURUM","VISA","DEBIT",UUID.randomUUID().toString()));
        freshNonce.put("tokenReference",input.tokenReference());
        UUID duplicatePreview=(UUID)cards.preview(a,validator.preview(freshNonce)).get("previewId");
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->cards.confirm(a,duplicatePreview)).getStatusCode());
        assertEquals(1,cards.list(a).size());
        assertTrue(cards.list(b).isEmpty());
        mvc.perform(get("/api/v1/nfc/cards").with(jwt().jwt(a))).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id.toString()));
        mvc.perform(get("/api/v1/nfc/cards").with(jwt().jwt(b))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ResponseStatusException.class,()->cards.get(b,id)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ResponseStatusException.class,()->cards.refresh(b,id)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ResponseStatusException.class,()->cards.remove(b,id)).getStatusCode());
        assertEquals("VERIFIED",cards.refresh(a,id).get("imageMatchType"));
        cards.remove(a,id);
        assertTrue(cards.list(a).isEmpty());
        assertEquals(3,db.queryForObject("select count(*) from nfc_card_event where card_id=?",Integer.class,id));
    }

    @Test void nonceReplayAndUnknownSensitiveFieldsAreRejected() throws Exception {
        NfcCardService cards=new NfcCardService(db,workspaces,fingerprints,issuers,images);
        Jwt a=user("replay-"+UUID.randomUUID());
        var input=validator.preview(json.readTree(body("MOCK_INDIA","RUPAY","DEBIT",UUID.randomUUID().toString())));
        assertEquals("GENERIC",cards.preview(a,input).get("imageMatchType"));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->cards.preview(a,input)).getStatusCode());
    }

    @Test void expiredPreviewCannotBeConfirmed() throws Exception {
        NfcCardService cards=new NfcCardService(db,workspaces,fingerprints,issuers,images);
        Jwt a=user("expired-"+UUID.randomUUID());
        UUID preview=(UUID)cards.preview(a,validator.preview(json.readTree(
                body("MOCK_AURUM","VISA","DEBIT",UUID.randomUUID().toString())))).get("previewId");
        db.update("update nfc_card_preview set expires_at=now()-interval '1 second' where id=?",preview);
        assertEquals(HttpStatus.GONE,assertThrows(ResponseStatusException.class,()->cards.confirm(a,preview)).getStatusCode());
        assertTrue(cards.list(a).isEmpty());
    }

    @Test void protectedHttpLifecycleRejectsSensitiveFieldsAndCrossUserReads() throws Exception {
        Jwt a=user("http-a-"+UUID.randomUUID()), b=user("http-b-"+UUID.randomUUID());
        String input=body("MOCK_AURUM","VISA","DEBIT",UUID.randomUUID().toString());
        mvc.perform(post("/api/v1/nfc/cards/preview").with(jwt().jwt(a))
                .contentType("application/json").content(input.replace("\"lastFour\"", "\"cvv\":\"123\",\"lastFour\"")))
                .andExpect(status().isBadRequest());
        String previewResponse=mvc.perform(post("/api/v1/nfc/cards/preview").with(jwt().jwt(a))
                .contentType("application/json").content(input))
                .andExpect(status().isOk()).andExpect(jsonPath("$.imageMatchType").value("VERIFIED"))
                .andReturn().getResponse().getContentAsString();
        String previewId=json.readTree(previewResponse).get("previewId").asText();
        mvc.perform(post("/api/v1/nfc/cards/confirm").with(jwt().jwt(b))
                .contentType("application/json").content("{\"previewId\":\""+previewId+"\"}"))
                .andExpect(status().isNotFound());
        String saved=mvc.perform(post("/api/v1/nfc/cards/confirm").with(jwt().jwt(a))
                .contentType("application/json").content("{\"previewId\":\""+previewId+"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.maskedNumber").value("•••• 4821"))
                .andReturn().getResponse().getContentAsString();
        String id=json.readTree(saved).get("id").asText();
        mvc.perform(get("/api/v1/nfc/cards/"+id).with(jwt().jwt(b))).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/nfc/cards/"+id+"/refresh").with(jwt().jwt(a))).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/nfc/cards/"+id).with(jwt().jwt(a))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/nfc/cards/"+id).with(jwt().jwt(a))).andExpect(status().isNotFound());
    }

    @Test void malformedAndSensitivePayloadsFailBeforePersistence() throws Exception {
        String valid=body("MOCK_AURUM","VISA","DEBIT",UUID.randomUUID().toString());
        var withCvv=(com.fasterxml.jackson.databind.node.ObjectNode)json.readTree(valid);
        withCvv.put("cvv","123");
        assertThrows(ResponseStatusException.class,()->validator.preview(withCvv));
        assertThrows(ResponseStatusException.class,()->validator.preview(json.readTree(valid.replace("tok_","4111111111111111"))));
        assertThrows(ResponseStatusException.class,()->validator.preview(json.readTree(valid.replaceFirst("tok_[A-Za-z0-9_-]{32}","tok_411111111111111111111111"))));
        assertThrows(ResponseStatusException.class,()->validator.preview(json.readTree(valid.replace("MOCK_AURUM","UNKNOWN_ISSUER").replace("nfc_","short"))));
        assertThrows(ResponseStatusException.class,()->validator.confirmation(json.readTree("{\"previewId\":\""+UUID.randomUUID()+"\",\"accessToken\":\"x\"}")));
        mvc.perform(get("/api/v1/nfc/cards")).andExpect(status().isUnauthorized());
    }

    private Jwt user(String subject) {
        Instant now=Instant.now();
        return Jwt.withTokenValue("test").header("alg","none").issuer("https://securetoken.google.com/aurum-banking-project")
                .subject(subject).issuedAt(now).expiresAt(now.plusSeconds(3600)).claim("email_verified",true).build();
    }
    private String testKey() {
        byte[] key=new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
    private String body(String issuer,String network,String type,String unique) {
        String random=unique.replace("-","");
        return """
                {"technology":"ISO_DEP","network":"%s","cardType":"%s","issuerIdentifier":"%s",
                 "lastFour":"4821","tokenReference":"tok_%s","nonce":"nfc_%s",
                 "clientTimestamp":"%s"}
                """.formatted(network,type,issuer,random,UUID.randomUUID().toString().replace("-",""),Instant.now());
    }
}
