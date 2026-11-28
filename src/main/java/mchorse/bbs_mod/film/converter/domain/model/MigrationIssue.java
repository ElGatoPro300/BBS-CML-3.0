package mchorse.bbs_mod.film.converter.domain.model;

/** Machine-readable diagnostic; adapters supply translated descriptions. */
public record MigrationIssue(String code, String path, String detail)
{}
