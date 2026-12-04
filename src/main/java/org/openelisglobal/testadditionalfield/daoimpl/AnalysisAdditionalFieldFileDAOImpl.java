package org.openelisglobal.testadditionalfield.daoimpl;

import java.util.Optional;
import org.openelisglobal.common.daoimpl.BaseDAOImpl;
import org.openelisglobal.testadditionalfield.dao.AnalysisAdditionalFieldFileDAO;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldFile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
public class AnalysisAdditionalFieldFileDAOImpl extends BaseDAOImpl<AnalysisAdditionalFieldFile, String>
        implements AnalysisAdditionalFieldFileDAO {
    public AnalysisAdditionalFieldFileDAOImpl() {
        super(AnalysisAdditionalFieldFile.class);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AnalysisAdditionalFieldFile> findFile(Integer analysisId, Integer definitionId) {
        return entityManager
                .createQuery("FROM AnalysisAdditionalFieldFile f WHERE f.analysisId = :analysis "
                        + "AND f.fieldDefinitionId = :definition", AnalysisAdditionalFieldFile.class)
                .setParameter("analysis", analysisId).setParameter("definition", definitionId).getResultStream()
                .findFirst();
    }

    @Override
    public void deleteFile(Integer analysisId, Integer definitionId) {
        findFile(analysisId, definitionId).ifPresent(this::delete);
    }
}
