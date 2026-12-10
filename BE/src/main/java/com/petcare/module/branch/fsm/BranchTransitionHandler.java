package com.petcare.module.branch.fsm;

import static com.petcare.module.branch.entity.BranchStatus.ACTIVE;
import static com.petcare.module.branch.entity.BranchStatus.CLOSED;
import static com.petcare.module.branch.entity.BranchStatus.DRAFT;
import static com.petcare.module.branch.entity.BranchStatus.SUSPENDED;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.petcare.module.branch.entity.BranchStatus;
import com.petcare.platform.fsm.StateMachineBase;

/** Bảng "2. Chi nhánh" và mở rộng "20. Chi nhánh" (UC13). */
@Component
public class BranchTransitionHandler extends StateMachineBase<BranchStatus> {

    @Override
    public Map<BranchStatus, Set<BranchStatus>> allowedTransitions() {
        return Map.of(
                DRAFT, Set.of(ACTIVE),
                ACTIVE, Set.of(SUSPENDED, CLOSED),
                SUSPENDED, Set.of(ACTIVE, CLOSED));
    }

    @Override
    public Set<BranchStatus> initialStates() {
        return Set.of(DRAFT);
    }
}
