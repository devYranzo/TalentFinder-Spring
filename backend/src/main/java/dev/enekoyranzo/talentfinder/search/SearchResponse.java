package dev.enekoyranzo.talentfinder.search;

import java.util.List;

public record SearchResponse(List<SearchHit> results) {
}