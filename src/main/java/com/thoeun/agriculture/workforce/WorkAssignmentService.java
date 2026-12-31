package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

/** Tasks: the employee and field must belong to the task's farm; finishing stamps the date. */
@Service
public class WorkAssignmentService extends CrudService<WorkAssignment> {

    public WorkAssignmentService(WorkAssignmentRepository repository) {
        super(repository, WorkAssignment.class, "Task");
    }

    @Override
    protected void validate(WorkAssignment incoming, WorkAssignment existing) {
        Long farmId = incoming.getFarmId();
        if (incoming.getEmployee() != null && !Objects.equals(incoming.getEmployee().getFarmId(), farmId)) {
            throw new BadRequestException("That employee works on a different farm");
        }
        if (incoming.getField() != null && !Objects.equals(incoming.getField().getFarmId(), farmId)) {
            throw new BadRequestException("That field belongs to a different farm");
        }
        if (incoming.getPriority() == null) {
            incoming.setPriority(WorkAssignment.Priority.MEDIUM);
        }
        if (incoming.getStatus() == null) {
            incoming.setStatus(WorkAssignment.TaskStatus.TODO);
        }
        boolean done = incoming.getStatus() == WorkAssignment.TaskStatus.DONE;
        boolean wasDone = existing != null && existing.getStatus() == WorkAssignment.TaskStatus.DONE;
        incoming.setCompletedDate(done ? (wasDone ? existing.getCompletedDate() : LocalDate.now()) : null);
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of();
    }
}
