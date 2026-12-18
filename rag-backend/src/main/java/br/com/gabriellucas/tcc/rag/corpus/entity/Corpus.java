package br.com.gabriellucas.tcc.rag.corpus.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "corpus")
public class Corpus {
    @Id
    @Column(length = 32)
    private String id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    protected Corpus() {
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
}
