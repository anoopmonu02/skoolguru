package com.smsweb.sms.services.exam;

import com.smsweb.sms.models.admin.ExamDetails;
import com.smsweb.sms.models.exam.*;
import com.smsweb.sms.repositories.exam.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Class exam setup: one per exam, class and medium. Always limited to the branch of the login. */
@Service
public class ClassSetupService {
    private final ExamClassSchemeRepository schemes;
    private final SubjectRepository subjects;
    private final ExamPartRepository parts;
    private final GradeScaleRepository scales;
    private final ExamWingRepository wings;
    private final ExamSettingsService settings;
    private final ExamLookup lookup;

    public ClassSetupService(ExamClassSchemeRepository schemes, SubjectRepository subjects, ExamPartRepository parts,
                             GradeScaleRepository scales, ExamWingRepository wings, ExamSettingsService settings,
                             ExamLookup lookup) {
        this.schemes = schemes;
        this.subjects = subjects;
        this.parts = parts;
        this.scales = scales;
        this.wings = wings;
        this.settings = settings;
        this.lookup = lookup;
    }

    public record SavedSetup(Long id, Long examId, Long gradeId, Long mediumId, String label, int subjectCount) {
    }

    /** All saved setups of the branch, newest session first. Used by the overview and by "Copy from". */
    @Transactional(readOnly = true)
    public List<SavedSetup> saved(Long schoolId) {
        return schemes.findByExamDetails_School_Id(schoolId).stream()
                .sorted(Comparator.<ExamClassScheme, Long>comparing(s -> s.getExamDetails().getAcademicYear().getId())
                        .reversed()
                        .thenComparing(s -> s.getExamDetails().getExamStartDate())
                        .thenComparing(s -> s.getGrade().getId())
                        .thenComparing(s -> s.getMedium().getId()))
                .map(s -> new SavedSetup(s.getId(), s.getExamDetails().getId(), s.getGrade().getId(), s.getMedium().getId(),
                        s.getExamDetails().getExamination().getExaminationName() + " "
                                + s.getExamDetails().getAcademicYear().getSessionFormat() + " \u00b7 "
                                + ExamText.classLabel(s.getGrade().getGradeName()) + " \u00b7 " + s.getMedium().getMediumName() + " medium",
                        s.getSubjects().size()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<SetupData> find(ExamDetails exam, Long gradeId, Long mediumId) {
        return schemes.findByExamDetails_IdAndGrade_IdAndMedium_Id(exam.getId(), gradeId, mediumId).map(this::toData);
    }

    /** A saved setup of this branch (any session), to copy into the screen. */
    @Transactional(readOnly = true)
    public SetupData copySource(Long schemeId, Long schoolId) {
        return schemes.findById(schemeId)
                .filter(s -> s.getExamDetails().getSchool().getId().equals(schoolId))
                .map(this::toData)
                .orElseThrow(() -> new IllegalArgumentException("Setup not found."));
    }

    /** An empty setup filled with the branch defaults. */
    @Transactional(readOnly = true)
    public SetupData blank(Long schoolId, Long gradeId) {
        ExamSettings defaults = settings.load(schoolId);
        RollNoOrder order = wings.findDistinctBySchool_IdOrderBySortOrderAscWingNameAsc(schoolId).stream()
                .filter(w -> w.getClasses().stream().anyMatch(c -> c.getGrade().getId().equals(gradeId)))
                .map(ExamWing::getRollNoOrder).findFirst().orElse(RollNoOrder.SECTION_SR_NO);
        int rank = Integer.parseInt(defaults.getRankTopN());
        return new SetupData(null, null, new java.math.BigDecimal(defaults.getPassPercent()), rank == 0 ? null : rank,
                null, order.name(), List.of(), List.of());
    }

    @Transactional
    public void save(ExamDetails exam, Long gradeId, Long mediumId, SetupData data) {
        Long schoolId = exam.getSchool().getId();
        Map<Long, Subject> subjectMap = subjects.findAll().stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
        Map<Long, ExamPart> partMap = parts.findAll().stream()
                .collect(Collectors.toMap(ExamPart::getId, Function.identity()));
        Map<Long, SetupRules.SubjectInfo> info = new HashMap<>();
        subjectMap.forEach((id, s) -> info.put(id, new SetupRules.SubjectInfo(s.getSubjectName(), s.getResultType())));
        SetupRules.check(data, info, partMap.keySet());

        ExamClassScheme scheme = schemes.findByExamDetails_IdAndGrade_IdAndMedium_Id(exam.getId(), gradeId, mediumId)
                .orElseGet(() -> {
                    ExamClassScheme s = new ExamClassScheme();
                    s.setExamDetails(exam);
                    s.setGrade(lookup.grade(gradeId));
                    s.setMedium(lookup.medium(mediumId));
                    return s;
                });
        if (scheme.getId() != null) {
            // Remove the old rows first, otherwise the new ones collide with their unique keys.
            scheme.getSubjects().clear();
            schemes.flush();
            scheme.getGroups().clear();
            schemes.flush();
        }
        scheme.setGradeScale(scale(data.gradeScaleId(), ScaleType.GRADE, schoolId));
        scheme.setDivisionScale(scale(data.divisionScaleId(), ScaleType.DIVISION, schoolId));
        scheme.setPassPercent(data.passPercent());
        scheme.setRankTopN(data.rankTopN());
        scheme.setRollNoStart(data.rollNoStart());
        scheme.setRollNoOrder("SECTION_NAME".equals(data.rollNoOrder()) ? RollNoOrder.SECTION_NAME : RollNoOrder.SECTION_SR_NO);

        Map<String, ExamElectiveGroup> groups = new HashMap<>();
        Set<String> codes = new HashSet<>();
        for (SetupData.Group row : data.groups() == null ? List.<SetupData.Group>of() : data.groups()) {
            ExamElectiveGroup group = new ExamElectiveGroup();
            group.setScheme(scheme);
            group.setGroupName(row.name().trim());
            group.setGroupCode(code(row, codes));
            group.setChooseCount(row.chooseCount());
            scheme.getGroups().add(group);
            groups.put(row.key(), group);
        }

        int order = 0;
        for (SetupData.SubjectRow row : data.subjects()) {
            Subject subject = subjectMap.get(row.subjectId());
            boolean graded = subject.getResultType() == ResultType.GRADE;
            ExamClassSubject item = new ExamClassSubject();
            item.setScheme(scheme);
            item.setSubject(subject);
            item.setSortOrder(order++);
            item.setOptional(row.optional());
            item.setElectiveGroup(row.optional() ? groups.get(row.groupKey()) : null);
            item.setCountsInTotal(!graded && row.countsInTotal());
            item.setCountsForResult(row.countsForResult());
            item.setPassMarks(graded ? null : row.passMarks());
            item.setGradeEntry(graded ? GradeEntry.valueOf(row.gradeEntry()) : null);
            item.setGradeScale(graded ? scale(row.gradeScaleId(), ScaleType.GRADE, schoolId) : null);
            if (!graded || item.getGradeEntry() == GradeEntry.FROM_MARKS) {
                addParts(item, row, partMap, graded);
            }
            scheme.getSubjects().add(item);
        }
        schemes.saveAndFlush(scheme);
    }

    @Transactional
    public void delete(ExamDetails exam, Long gradeId, Long mediumId) {
        ExamClassScheme scheme = schemes.findByExamDetails_IdAndGrade_IdAndMedium_Id(exam.getId(), gradeId, mediumId)
                .orElseThrow(() -> new IllegalArgumentException("There is no saved setup to delete."));
        scheme.getSubjects().clear();
        schemes.flush();
        schemes.delete(scheme);
        schemes.flush();
    }

    private void addParts(ExamClassSubject item, SetupData.SubjectRow row, Map<Long, ExamPart> partMap, boolean graded) {
        int order = 0;
        for (SetupData.Part source : row.parts()) {
            ExamClassSubjectPart part = new ExamClassSubjectPart();
            part.setClassSubject(item);
            part.setExamPart(partMap.get(source.partId()));
            part.setMaxMarks(source.maxMarks());
            part.setPassMarks(graded ? null : source.passMarks());
            part.setEntryMode(EntryMode.valueOf(source.entryMode()));
            part.setAllowHalfMarks(source.allowHalfMarks());
            part.setSortOrder(order++);
            if (part.getEntryMode() == EntryMode.COMPONENTS) {
                int position = 0;
                for (SetupData.Component c : source.components()) {
                    ExamSubjectComponent component = new ExamSubjectComponent();
                    component.setPart(part);
                    component.setLabel(c.label().trim());
                    component.setMaxMarks(c.maxMarks());
                    component.setSortOrder(position++);
                    part.getComponents().add(component);
                }
            }
            item.getParts().add(part);
        }
    }

    /** A group keeps its code; a new one gets it from its name (student choices are matched by this code). */
    private static String code(SetupData.Group row, Set<String> used) {
        String base = row.code() != null && !row.code().isBlank() ? row.code().trim()
                : row.name().trim().toUpperCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", "_");
        base = base.length() > 26 ? base.substring(0, 26) : base;
        String code = base;
        for (int i = 2; !used.add(code); i++) {
            code = base + "_" + i;
        }
        return code;
    }

    private GradeScale scale(Long id, ScaleType type, Long schoolId) {
        if (id == null) {
            return null;
        }
        return scales.findByIdAndSchool_Id(id, schoolId).filter(s -> s.getScaleType() == type)
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid scale."));
    }

    private SetupData toData(ExamClassScheme s) {
        List<SetupData.Group> groups = s.getGroups().stream()
                .map(g -> new SetupData.Group(g.getGroupCode(), g.getGroupCode(), g.getGroupName(), g.getChooseCount()))
                .toList();
        List<SetupData.SubjectRow> rows = s.getSubjects().stream()
                .map(i -> new SetupData.SubjectRow(i.getSubject().getId(), i.isOptional(),
                        i.getElectiveGroup() == null ? null : i.getElectiveGroup().getGroupCode(),
                        i.isCountsInTotal(), i.isCountsForResult(), i.getPassMarks(),
                        i.getGradeEntry() == null ? null : i.getGradeEntry().name(),
                        i.getGradeScale() == null ? null : i.getGradeScale().getId(),
                        i.getParts().stream().map(p -> new SetupData.Part(p.getExamPart().getId(), p.getMaxMarks(),
                                p.getPassMarks(), p.getEntryMode().name(), p.isAllowHalfMarks(),
                                p.getComponents().stream()
                                        .map(c -> new SetupData.Component(c.getLabel(), c.getMaxMarks()))
                                        .toList())).toList()))
                .toList();
        return new SetupData(s.getGradeScale() == null ? null : s.getGradeScale().getId(),
                s.getDivisionScale() == null ? null : s.getDivisionScale().getId(),
                s.getPassPercent(), s.getRankTopN(), s.getRollNoStart(), s.getRollNoOrder().name(), groups, rows);
    }
}
