package es.udc.fic.fictionary.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.LocalDate;

/** Temporada de una serie (valor embebido en {@link Title}; tabla title_season). */
@Embeddable
public class Season {

    @Column(name = "season_number", nullable = false)
    private int number;

    @Column(length = 300)
    private String name;

    @Column(name = "episode_count", nullable = false)
    private int episodeCount;

    @Column(name = "air_date")
    private LocalDate airDate;

    protected Season() {
        // Requerido por JPA
    }

    public Season(int number, String name, int episodeCount, LocalDate airDate) {
        this.number = number;
        this.name = name;
        this.episodeCount = Math.max(0, episodeCount);
        this.airDate = airDate;
    }

    public int getNumber() { return number; }
    public String getName() { return name; }
    public int getEpisodeCount() { return episodeCount; }
    public LocalDate getAirDate() { return airDate; }
}
