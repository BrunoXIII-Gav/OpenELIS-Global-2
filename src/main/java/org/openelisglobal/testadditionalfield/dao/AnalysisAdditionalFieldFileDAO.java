package org.openelisglobal.testadditionalfield.dao;

import java.util.Optional;
import org.openelisglobal.common.dao.BaseDAO;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldFile;

public interface AnalysisAdditionalFieldFileDAO extends BaseDAO<AnalysisAdditionalFieldFile, String> {
    Optional<AnalysisAdditionalFieldFile> findFile(Integer analysisId, Integer fieldDefinitionId);

    void deleteFile(Integer analysisId, Integer fieldDefinitionId);
}
