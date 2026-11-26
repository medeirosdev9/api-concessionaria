package br.com.concessionaria.api;

import static br.com.concessionaria.api.DadosDeTeste.JSON_VALIDO;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import br.com.concessionaria.api.repository.VeiculoRepository;

/**
 * Teste de integração do fluxo completo do CRUD: aplicação Spring Boot inteira, banco H2 real
 * e requisições HTTP simuladas com MockMvc. O banco é limpo antes de cada teste.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Fluxo completo do CRUD (integração)")
class VeiculoCrudIT {

    private static final String URL = "/api/veiculos";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private VeiculoRepository repository;

    @BeforeEach
    void limparBanco() {
        repository.deleteAll();
    }

    private String cadastrar(String json) throws Exception {
        MvcResult resultado = mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn();
        return resultado.getResponse().getHeader("Location");
    }

    @Test
    @DisplayName("cadastra, consulta, lista, atualiza e exclui um veículo")
    void cicloDeVidaCompleto() throws Exception {
        // Cadastro com placa a ser normalizada
        String location = cadastrar(JSON_VALIDO.replace("\"ABC1D23\"", "\" abc-1d23 \""));
        String caminho = location.replace("http://localhost", "");

        // Consulta
        mockMvc.perform(get(caminho))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placa").value("ABC1D23"))
                .andExpect(jsonPath("$.preco").value(125990.5))
                .andExpect(jsonPath("$.status").value("DISPONIVEL"));

        // Listagem
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Atualização completa mantendo a própria placa
        mockMvc.perform(put(caminho).contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO.replace("\"DISPONIVEL\"", "\"VENDIDO\"").replace("15000", "15100")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VENDIDO"))
                .andExpect(jsonPath("$.quilometragem").value(15100))
                .andExpect(jsonPath("$.placa").value("ABC1D23"));

        // Exclusão
        mockMvc.perform(delete(caminho))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        // Recurso não existe mais
        mockMvc.perform(get(caminho))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Veículo não encontrado"));
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    @DisplayName("Location do cadastro aponta para o recurso criado")
    void locationApontaParaRecurso() throws Exception {
        String location = cadastrar(JSON_VALIDO);

        mockMvc.perform(get(location.replace("http://localhost", "")))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.placa").value("ABC1D23"));
    }

    @Test
    @DisplayName("rejeita com 409 o cadastro de placa já existente, inclusive com formatação diferente")
    void cadastroDuplicado() throws Exception {
        cadastrar(JSON_VALIDO);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO.replace("\"ABC1D23\"", "\"abc-1d23\"")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Placa duplicada"));
    }

    @Test
    @DisplayName("rejeita com 409 a atualização para placa de outro veículo")
    void atualizacaoComPlacaDeOutroVeiculo() throws Exception {
        cadastrar(JSON_VALIDO);
        String segundo = cadastrar(JSON_VALIDO.replace("\"ABC1D23\"", "\"XYZ9876\""));

        mockMvc.perform(put(segundo.replace("http://localhost", "")).contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Já existe um veículo cadastrado com a placa ABC1D23."));
    }

    @Test
    @DisplayName("rejeita com 400 o ano acima do ano atual + 1")
    void anoMuitoAlto() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO.replace("2024", "9999")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[0].campo").value("ano"));
    }

    @Test
    @DisplayName("lista os veículos em ordem crescente de ID")
    void listagemOrdenada() throws Exception {
        cadastrar(JSON_VALIDO);
        cadastrar(JSON_VALIDO.replace("\"ABC1D23\"", "\"XYZ9876\""));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].placa").value("ABC1D23"))
                .andExpect(jsonPath("$[1].placa").value("XYZ9876"));
    }

    @Test
    @DisplayName("expõe a especificação OpenAPI com os endpoints de veículos")
    void especificacaoOpenApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("API Concessionária"))
                .andExpect(jsonPath("$.paths['/api/veiculos']").exists())
                .andExpect(jsonPath("$.paths['/api/veiculos/{id}']").exists());
    }
}
