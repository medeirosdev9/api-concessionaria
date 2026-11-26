package br.com.concessionaria.api.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.concessionaria.api.dto.VeiculoRequest;
import br.com.concessionaria.api.dto.VeiculoResponse;
import br.com.concessionaria.api.service.VeiculoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(VeiculoController.CAMINHO)
@Tag(name = "Veículos", description = "Gerenciamento do estoque de veículos da concessionária")
public class VeiculoController {

    public static final String CAMINHO = "/api/veiculos";

    private static final String EXEMPLO_REQUISICAO = """
            {
              "marca": "Toyota",
              "modelo": "Corolla XEi",
              "ano": 2024,
              "placa": "ABC1D23",
              "cor": "Prata",
              "quilometragem": 15000,
              "preco": 125990.00,
              "status": "DISPONIVEL"
            }""";

    private final VeiculoService veiculoService;

    public VeiculoController(VeiculoService veiculoService) {
        this.veiculoService = veiculoService;
    }

    @PostMapping
    @Operation(summary = "Cadastrar veículo",
            description = "Cadastra um novo veículo no estoque. A placa é normalizada e deve ser única.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(examples = @ExampleObject(name = "Veículo Mercosul",
                            value = EXEMPLO_REQUISICAO))))
    @ApiResponse(responseCode = "201", description = "Veículo cadastrado",
            headers = @Header(name = "Location", description = "URI do veículo criado"))
    @ApiResponse(responseCode = "400", description = "Dados inválidos, JSON malformado ou status inexistente",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Placa já cadastrada para outro veículo",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<VeiculoResponse> cadastrar(@Valid @RequestBody VeiculoRequest request,
            UriComponentsBuilder uriBuilder) {
        VeiculoResponse veiculo = veiculoService.cadastrar(request);
        URI location = uriBuilder.path(CAMINHO + "/{id}").buildAndExpand(veiculo.id()).toUri();
        return ResponseEntity.created(location).body(veiculo);
    }

    @GetMapping
    @Operation(summary = "Listar veículos",
            description = "Retorna todos os veículos ordenados pelo ID. Retorna lista vazia quando não há veículos.")
    @ApiResponse(responseCode = "200", description = "Lista de veículos",
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = VeiculoResponse.class))))
    public List<VeiculoResponse> listar() {
        return veiculoService.listar();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar veículo por ID")
    @ApiResponse(responseCode = "200", description = "Veículo encontrado")
    @ApiResponse(responseCode = "400", description = "ID em formato inválido",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Veículo não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public VeiculoResponse buscarPorId(@Parameter(description = "ID do veículo", example = "1") @PathVariable Long id) {
        return veiculoService.buscarPorId(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar veículo",
            description = "Atualiza todos os dados do veículo (substituição completa). "
                    + "É permitido manter a placa do próprio veículo.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(examples = @ExampleObject(name = "Veículo Mercosul",
                            value = EXEMPLO_REQUISICAO))))
    @ApiResponse(responseCode = "200", description = "Veículo atualizado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos, JSON malformado ou status inexistente",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Veículo não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Placa pertence a outro veículo",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public VeiculoResponse atualizar(@Parameter(description = "ID do veículo", example = "1") @PathVariable Long id,
            @Valid @RequestBody VeiculoRequest request) {
        return veiculoService.atualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Excluir veículo")
    @ApiResponse(responseCode = "204", description = "Veículo excluído (sem corpo)")
    @ApiResponse(responseCode = "404", description = "Veículo não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> excluir(@Parameter(description = "ID do veículo", example = "1") @PathVariable Long id) {
        veiculoService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
