package tn.ecole.fun.repo;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import tn.ecole.fun.model.Grade;
import tn.ecole.fun.model.Role;
import tn.ecole.fun.model.School;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface BiRepository extends Repository<Grade, Long> {

    interface LevelCountRow {
        String getLevel();
        Long getStudentCount();
    }

    interface ClassPopulationRow {
        Long getClassId();
        String getLabel();
        Long getStudentCount();
        Integer getCapacity();
    }

    interface MonthlyRevenueRow {
        Integer getYear();
        Integer getMonth();
        BigDecimal getAmount();
    }

    interface SchoolYearCountRow {
        String getSchoolYear();
        Long getStudentCount();
    }

    interface StudentFinanceRow {
        Long getStudentId();
        String getFirstName();
        String getLastName();
        Long getParentId();
        Long getClassId();
        String getClassLabel();
        BigDecimal getTuitionDue();
        BigDecimal getAmountPaid();
    }

    interface StudentSubjectAverageRow {
        Long getStudentId();
        String getStudentName();
        Long getClassId();
        String getClassLabel();
        String getLevel();
        Long getSubjectId();
        String getSubjectName();
        Double getCoefficient();
        Double getAverageScore();
    }

    interface StudentSubjectTrimesterAverageRow {
        Long getStudentId();
        Integer getTrimester();
        Long getSubjectId();
        Double getCoefficient();
        Double getAverageScore();
    }

    interface SubjectAverageRow {
        Long getSubjectId();
        String getSubjectName();
        Double getAverageScore();
        Long getStudentCount();
    }

    @Query("""
            select count(s) from tn.ecole.fun.model.Student s
            where s.school = :school and s.deleted = false
            """)
    long countStudents(@Param("school") School school);

    @Query("""
            select count(u) from AppUser u
            where u.school = :school and u.role = :role and u.deleted = false
            """)
    long countUsersByRole(@Param("school") School school, @Param("role") Role role);

    @Query("""
            select count(c) from tn.ecole.fun.model.SchoolClass c
            where c.school = :school and c.deleted = false
            """)
    long countClasses(@Param("school") School school);

    @Query("""
            select coalesce(c.level, 'Non affecté') as level, count(s) as studentCount
            from tn.ecole.fun.model.Student s
            left join s.schoolClass c on c.school = :school and c.deleted = false
            where s.school = :school and s.deleted = false
            group by coalesce(c.level, 'Non affecté')
            order by coalesce(c.level, 'Non affecté')
            """)
    List<LevelCountRow> countStudentsByLevel(@Param("school") School school);

    @Query("""
            select c.id as classId,
                   concat(c.level, case when c.section is null or c.section = ''
                       then '' else concat(' ', c.section) end) as label,
                   count(s) as studentCount,
                   c.capacity as capacity
            from tn.ecole.fun.model.SchoolClass c
            left join tn.ecole.fun.model.Student s
                on s.schoolClass = c and s.school = :school and s.deleted = false
            where c.school = :school and c.deleted = false
            group by c.id, c.level, c.section, c.capacity
            order by c.level, c.section
            """)
    List<ClassPopulationRow> classPopulations(@Param("school") School school);

    @Query("""
            select coalesce(sum(s.tuitionDue), 0) from tn.ecole.fun.model.Student s
            where s.school = :school and s.deleted = false
            """)
    BigDecimal totalTuitionDue(@Param("school") School school);

    @Query("""
            select coalesce(sum(p.amount), 0) from tn.ecole.fun.model.Payment p
            where p.school = :school and p.deleted = false
              and p.student.school = :school and p.student.deleted = false
            """)
    BigDecimal totalPayments(@Param("school") School school);

    @Query("""
            select year(p.paidAt) as year, month(p.paidAt) as month, sum(p.amount) as amount
            from tn.ecole.fun.model.Payment p
            where p.school = :school and p.deleted = false and p.paidAt is not null
              and p.student.school = :school and p.student.deleted = false
            group by year(p.paidAt), month(p.paidAt)
            order by year(p.paidAt), month(p.paidAt)
            """)
    List<MonthlyRevenueRow> revenueByMonth(@Param("school") School school);

    @Query("""
            select year(p.paidAt) as year, month(p.paidAt) as month, sum(p.amount) as amount
            from tn.ecole.fun.model.Payment p
            where p.school = :school and p.deleted = false and p.paidAt is not null
              and p.paidAt <= :throughDate
              and p.student.school = :school and p.student.deleted = false
            group by year(p.paidAt), month(p.paidAt)
            order by year(p.paidAt), month(p.paidAt)
            """)
    List<MonthlyRevenueRow> historicalRevenueByMonth(
            @Param("school") School school, @Param("throughDate") LocalDate throughDate);

    @Query("""
            select s.anneeScolaire as schoolYear, count(s) as studentCount
            from tn.ecole.fun.model.Student s
            where s.school = :school and s.deleted = false and s.anneeScolaire is not null
            group by s.anneeScolaire
            order by s.anneeScolaire
            """)
    List<SchoolYearCountRow> studentsBySchoolYear(@Param("school") School school);

    @Query("""
            select s.id as studentId, s.firstName as firstName, s.lastName as lastName,
                   parent.id as parentId,
                   c.id as classId,
                   concat(c.level, case when c.section is null or c.section = ''
                       then '' else concat(' ', c.section) end) as classLabel,
                   s.tuitionDue as tuitionDue, sum(p.amount) as amountPaid
            from tn.ecole.fun.model.Student s
            left join s.parent parent
            left join s.schoolClass c on c.school = :school and c.deleted = false
            left join tn.ecole.fun.model.Payment p
                on p.student = s and p.school = :school and p.deleted = false
            where s.school = :school and s.deleted = false
            group by s.id, s.firstName, s.lastName, parent.id,
                     c.id, c.level, c.section, s.tuitionDue
            """)
    List<StudentFinanceRow> studentFinances(@Param("school") School school);

    @Query("""
            select g.student.id as studentId,
                   concat(g.student.firstName, ' ', g.student.lastName) as studentName,
                   c.id as classId,
                   concat(c.level,
                       case when c.section is null or c.section = ''
                       then '' else concat(' ', c.section) end) as classLabel,
                   c.level as level,
                   g.subject.id as subjectId, g.subject.name as subjectName,
                   g.subject.coefficient as coefficient, avg(g.score) as averageScore
            from tn.ecole.fun.model.Grade g
            left join g.student.schoolClass c on c.school = :school and c.deleted = false
            where g.school = :school and g.deleted = false
              and g.student.school = :school and g.student.deleted = false
              and g.subject.school = :school and g.subject.deleted = false
            group by g.student.id, g.student.firstName, g.student.lastName,
                     c.id, c.level, c.section,
                     g.subject.id, g.subject.name, g.subject.coefficient
            """)
    List<StudentSubjectAverageRow> studentSubjectAverages(@Param("school") School school);

    @Query("""
            select g.student.id as studentId, g.trimester as trimester,
                   g.subject.id as subjectId, g.subject.coefficient as coefficient,
                   avg(g.score) as averageScore
            from tn.ecole.fun.model.Grade g
            where g.school = :school and g.deleted = false
              and g.student.school = :school and g.student.deleted = false
              and g.subject.school = :school and g.subject.deleted = false
            group by g.student.id, g.trimester, g.subject.id, g.subject.coefficient
            """)
    List<StudentSubjectTrimesterAverageRow> studentSubjectTrimesterAverages(@Param("school") School school);

    @Query("""
            select g.subject.id as subjectId, g.subject.name as subjectName,
                   avg(g.score) as averageScore, count(distinct g.student.id) as studentCount
            from tn.ecole.fun.model.Grade g
            where g.school = :school and g.deleted = false
              and g.student.school = :school and g.student.deleted = false
              and g.subject.school = :school and g.subject.deleted = false
            group by g.subject.id, g.subject.name
            order by avg(g.score) desc, g.subject.name
            """)
    List<SubjectAverageRow> subjectAverages(@Param("school") School school);
}
