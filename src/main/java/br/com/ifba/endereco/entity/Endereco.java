package br.com.ifba.endereco.entity;


import br.com.ifba.infraestructure.PersistenceEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        indexes = {
                @Index(name = "idx_endereco_bairro", columnList = "bairro")
        }
)
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Endereco extends PersistenceEntity {
    private String cep;
    private String logradouro;
    private String numero;
    private String bairro;
}
