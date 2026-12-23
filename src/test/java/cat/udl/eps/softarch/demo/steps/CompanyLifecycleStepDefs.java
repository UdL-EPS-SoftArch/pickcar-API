package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.Document;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.DocumentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

/** Company registration, company documents and company review queue over REST (#134). */
public class CompanyLifecycleStepDefs {

    private static final String COMPANY_ENTITY_TYPE = "Company";

    private final StepDefs stepDefs;
    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final DocumentRepository documentRepository;

    public CompanyLifecycleStepDefs(StepDefs stepDefs, UserRepository userRepository,
                                    CompanyRepository companyRepository, DocumentRepository documentRepository) {
        this.stepDefs = stepDefs;
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
        this.documentRepository = documentRepository;
    }

    private Company companyWithCif(String cif) {
        return companyRepository.findByCif(cif).orElseThrow();
    }

    private Document documentNamed(String fileName) {
        return documentRepository.findByFileName(fileName).stream().findFirst().orElseThrow();
    }

    private Document companyDocument(String fileName, String contentType, long size, String cif) {
        Document document = new Document();
        document.setFileName(fileName);
        document.setContentType(contentType);
        document.setFileSize(size);
        document.setStoragePath("/uploads/companies/" + fileName);
        document.setEntityType(COMPANY_ENTITY_TYPE);
        document.setEntityId(companyWithCif(cif).getId());
        return document;
    }

    private void postJson(String uri, Object body) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(stepDefs.mapper.writeValueAsString(body))
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I create a new company with CIF {string} and a blank {string}")
    public void iCreateACompanyWithABlankField(String cif, String field) throws Throwable {
        Map<String, Object> company = new HashMap<>(Map.of(
            "legalName", "Sample Rentals SL",
            "cif", cif,
            "address", "Carrer Major 1, Lleida",
            "cifDocument", "cif-doc",
            "insuranceDocument", "insurance-doc"));
        company.put(field, "");
        postJson("/companies", company);
    }

    @When("I list the companies with status {string}")
    public void iListTheCompaniesWithStatus(String status) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/companies/search/findByStatus")
                    .param("status", status)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The company list has the CIFs {string}")
    public void theCompanyListHasTheCifs(String cifs) throws Throwable {
        Set<String> expected = new HashSet<>(Arrays.asList(cifs.split("\\s*,\\s*")));
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        JsonNode companies = stepDefs.mapper.readTree(body).path("_embedded").path("companies");
        Set<String> returned = new HashSet<>();
        companies.forEach(c -> returned.add(c.path("cif").asString()));
        assertEquals(expected, returned);
    }

    @Given("There is a company document {string} for company {string} uploaded by {string}")
    public void thereIsACompanyDocument(String fileName, String cif, String email) {
        Document document = companyDocument(fileName, "application/pdf", 1024, cif);
        document.setUploadedBy(userRepository.findByEmail(email).orElseThrow());
        documentRepository.save(document);
    }

    @When("I upload the company document {string} for company {string}")
    public void iUploadTheCompanyDocument(String fileName, String cif) throws Throwable {
        postJson("/documents", companyDocument(fileName, "application/pdf", 1024, cif));
    }

    @When("I upload the company document {string} of type {string} and size {long} for company {string}")
    public void iUploadTheCompanyDocumentOfType(String fileName, String contentType, long size, String cif)
            throws Throwable {
        postJson("/documents", companyDocument(fileName, contentType, size, cif));
    }

    @And("The document {string} is linked to the company with CIF {string}")
    public void theDocumentIsLinkedToTheCompany(String fileName, String cif) {
        Document document = documentNamed(fileName);
        assertEquals(COMPANY_ENTITY_TYPE, document.getEntityType());
        assertEquals(companyWithCif(cif).getId(), document.getEntityId());
    }

    @And("The company document {string} has status {string}")
    public void theCompanyDocumentHasStatus(String fileName, String status) {
        assertEquals(Document.Status.valueOf(status), documentNamed(fileName).getStatus());
    }
}
