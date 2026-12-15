package com.petcare.module.branch.fsm;

import static com.petcare.module.branch.entity.BranchStatus.ACTIVE;
import static com.petcare.module.branch.entity.BranchStatus.CLOSED;
import static com.petcare.module.branch.entity.BranchStatus.DRAFT;
import static com.petcare.module.branch.entity.BranchStatus.SUSPENDED;

import java.util.Map;
import java.util.Set;

import com.petcare.module.branch.entity.BranchStatus;
import com.petcare.platform.fsm.FsmTransitionTestBase;
import com.petcare.platform.fsm.StateMachineBase;

/**
 * Bản sao độc lập của bảng "2 & 20. Chi nhánh" (docs/03 & docs/08 §F.1): #1 — → DRAFT, #2 DRAFT → ACTIVE,
 * UC13 ACTIVE → SUSPENDED/CLOSED, SUSPENDED → ACTIVE/CLOSED.
 */
class BranchTransitionHandlerTest extends FsmTransitionTestBase<BranchStatus> {

    @Override
    protected StateMachineBase<BranchStatus> handler() {
        return new BranchTransitionHandler();
    }

    @Override
    protected Class<BranchStatus> stateType() {
        return BranchStatus.class;
    }

    @Override
    protected Map<BranchStatus, Set<BranchStatus>> expectedTransitions() {
        return Map.of(
                DRAFT, Set.of(ACTIVE),
                ACTIVE, Set.of(SUSPENDED, CLOSED),
                SUSPENDED, Set.of(ACTIVE, CLOSED));
    }

    @Override
    protected Set<BranchStatus> expectedInitialStates() {
        return Set.of(DRAFT);
    }
}
