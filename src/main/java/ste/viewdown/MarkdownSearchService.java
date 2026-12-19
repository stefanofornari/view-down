package ste.viewdown;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.queryparser.classic.MultiFieldQueryParser;
import org.apache.lucene.queryparser.classic.ParseException;
import org.apache.lucene.queryparser.classic.QueryParserBase;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;

/**
 * Runs plain keyword/phrase searches (no Lucene query syntax exposed) across
 * a Markdown search index built by {@link SearchIndexer}, matching against
 * both the file name and content fields.
 */
public class MarkdownSearchService {

    private static final Logger LOGGER = Logger.getLogger(MarkdownSearchService.class.getName());
    private static final int MAX_RESULTS = 10_000;
    private static final String[] SEARCHED_FIELDS = {SearchIndexer.FIELD_NAME, SearchIndexer.FIELD_CONTENT};

    /**
     * Searches {@code indexDirectory} for {@code queryText}, returning the
     * paths of matching Markdown files. Returns an empty set when the query
     * is blank, the index doesn't exist, or nothing matches.
     */
    public Set<Path> search(Path indexDirectory, String queryText) {
        return search(indexDirectory, queryText, java.nio.file.FileSystems.getDefault());
    }

    /**
     * Same as {@link #search(Path, String)}, but resolves the stored file
     * paths on {@code fileSystem} rather than the default one, so matches
     * can be looked up correctly when the indexed content root lives on a
     * non-default file system (e.g. an open archive).
     */
    public Set<Path> search(Path indexDirectory, String queryText, java.nio.file.FileSystem fileSystem) {
        if (queryText == null || queryText.isBlank()) {
            return Set.of();
        }
        if (!Files.isDirectory(indexDirectory)) {
            return Set.of();
        }
        try (Directory directory = FSDirectory.open(indexDirectory);
                DirectoryReader reader = DirectoryReader.open(directory)) {
            return search(reader, queryText, fileSystem);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Unable to search index at " + indexDirectory, e);
            return Set.of();
        }
    }

    private Set<Path> search(DirectoryReader reader, String queryText, java.nio.file.FileSystem fileSystem)
            throws IOException {
        Query query = parseQuery(queryText);
        if (query == null) {
            return Set.of();
        }
        IndexSearcher searcher = new IndexSearcher(reader);
        TopDocs topDocs = searcher.search(query, MAX_RESULTS);
        StoredFields storedFields = reader.storedFields();
        Set<Path> matches = new HashSet<>();
        for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
            String path = storedFields.document(scoreDoc.doc).get(SearchIndexer.FIELD_PATH);
            if (path != null) {
                matches.add(fileSystem.getPath(path));
            }
        }
        return matches;
    }

    private Query parseQuery(String queryText) {
        MultiFieldQueryParser parser = new MultiFieldQueryParser(SEARCHED_FIELDS, new StandardAnalyzer());
        try {
            return parser.parse(QueryParserBase.escape(queryText));
        } catch (ParseException e) {
            LOGGER.log(Level.WARNING, "Unable to parse search query `" + queryText + "`", e);
            return null;
        }
    }
}
