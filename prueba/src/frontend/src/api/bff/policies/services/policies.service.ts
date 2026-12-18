import type { Caller } from '../../shared/caller';
import type { Page } from '@shared/contracts/common.contract';
import type {
  CancelSimulationRequest,
  CancelSimulation,
  EndorseSimulationRequest,
  EndorseSimulation,
  CancelPolicyRequest,
  CancelPolicyResult,
  EndorsePolicyRequest,
  EndorsePolicyResult,
  PolicyDetails,
  PolicyDetailsQuery,
  PolicySearchQuery,
  PolicySummary,
  PremiumMovement,
  PremiumMovementsQuery,
  WithdrawCancellationRequest,
  WithdrawEndorsementResult,
  WithdrawCancellationResult,
} from '@shared/contracts/policy.contract';
import type { PoliciesRepository } from '../repositories/policies.repository';

/**
 * Policy use cases. Today each one is a single backend call; orchestration
 * (several calls, aggregation for a page) goes here, never in the controller
 * or the repository.
 */
export class PoliciesService {
  constructor(private readonly policies: PoliciesRepository) {}

  search(caller: Caller, query: PolicySearchQuery): Promise<Page<PolicySummary>> {
    return this.policies.search(caller, query);
  }

  findById(caller: Caller, policyId: string, query: PolicyDetailsQuery): Promise<PolicyDetails> {
    return this.policies.findById(caller, policyId, query);
  }

  findMovements(
    caller: Caller,
    policyId: string,
    query: PremiumMovementsQuery,
  ): Promise<Page<PremiumMovement>> {
    return this.policies.findMovements(caller, policyId, query);
  }

  simulateEndorse(
    caller: Caller,
    policyId: string,
    request: EndorseSimulationRequest,
  ): Promise<EndorseSimulation> {
    return this.policies.simulateEndorse(caller, policyId, request);
  }
  simulateCancel(
    caller: Caller,
    policyId: string,
    request: CancelSimulationRequest,
  ): Promise<CancelSimulation> {
    return this.policies.simulateCancel(caller, policyId, request);
  }
  endorse(
    caller: Caller,
    policyId: string,
    idempotencyKey: string,
    request: EndorsePolicyRequest,
  ): Promise<EndorsePolicyResult> {
    return this.policies.endorse(caller, policyId, idempotencyKey, request);
  }

  cancel(
    caller: Caller,
    policyId: string,
    idempotencyKey: string,
    request: CancelPolicyRequest,
  ): Promise<CancelPolicyResult> {
    return this.policies.cancel(caller, policyId, idempotencyKey, request);
  }

  withdrawEndorsement(
    caller: Caller,
    policyId: string,
    version: number,
    idempotencyKey: string,
    request: WithdrawCancellationRequest,
  ): Promise<WithdrawEndorsementResult> {
    return this.policies.withdrawEndorsement(caller, policyId, version, idempotencyKey, request);
  }

  withdrawCancellation(
    caller: Caller,
    policyId: string,
    idempotencyKey: string,
    request: WithdrawCancellationRequest,
  ): Promise<WithdrawCancellationResult> {
    return this.policies.withdrawCancellation(caller, policyId, idempotencyKey, request);
  }
}
