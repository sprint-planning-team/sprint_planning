export function scoreEmployeeForTask(employee, task) {
  const required = task.requiredSkills || [];
  if (required.length === 0) {
    return {
      score: 70,
      explanation: `their general ${employee.role} background fits this task`,
    };
  }
  const empSkills = employee.skills || [];
  const totalPossible = required.length * 3.0;
  let earned = 0;
  const matched = [];

  for (const req of required) {
    const reqNorm = req.trim().toLowerCase();
    const found = empSkills.find((s) => {
      const sn = s.name.trim().toLowerCase();
      return sn === reqNorm || sn.includes(reqNorm) || reqNorm.includes(sn);
    });
    if (found) {
      const lvl = (found.level || 'Intermediate').toLowerCase();
      earned += lvl === 'expert' ? 3.0 : lvl === 'intermediate' ? 2.0 : 1.2;
      matched.push(`${found.level} ${found.name}`);
    } else if ((employee.role || '').toLowerCase().includes(reqNorm)) {
      earned += 1.0;
      matched.push(`role alignment (${req})`);
    }
  }

  const score = Math.round(Math.min(100, (earned / totalPossible) * 100));
  if (matched.length === 0) {
    return {
      score: Math.max(15, score),
      explanation: `they are available as a ${employee.role} (partial skill overlap)`,
    };
  }
  return {
    score,
    explanation: `they bring ${matched.join(', ')} matching the task requirements`,
  };
}

export function computeTeamWorkload(sprint, employeesFallback = []) {
  const team = sprint?.teamMembers?.length ? sprint.teamMembers : employeesFallback;
  const usedMap = {};
  const countMap = {};

  (sprint?.allocations || []).forEach((a) => {
    if (!a.assignedEmployeeId) return;
    usedMap[a.assignedEmployeeId] = (usedMap[a.assignedEmployeeId] || 0) + Number(a.estimatedHours || 0);
    countMap[a.assignedEmployeeId] = (countMap[a.assignedEmployeeId] || 0) + 1;
  });

  return team.map((emp) => {
    const allocated = Math.round((usedMap[emp.id] || 0) * 10) / 10;
    const max = Number(emp.maxCapacityHours || 0);
    const pct = max > 0 ? Math.round((allocated / max) * 100) : 0;
    const overloaded = allocated > max + 0.01;
    const nearLimit = !overloaded && pct >= 85;
    return {
      ...emp,
      allocatedHours: allocated,
      remainingHours: Math.round((max - allocated) * 10) / 10,
      utilizationPct: pct,
      taskCount: countMap[emp.id] || 0,
      overloaded,
      nearLimit,
    };
  });
}

export function computeRiskFlagsLocal(employees, backlogMap, allocations, unassignedIds, bufferPct) {
  const flags = [];
  const used = {};
  const assignedIds = new Set();

  allocations.forEach((a) => {
    if (a.assignedEmployeeId) {
      used[a.assignedEmployeeId] = (used[a.assignedEmployeeId] || 0) + Number(a.estimatedHours || 0);
    }
    assignedIds.add(a.backlogItemId);
    if (a.skillMatchScore < 50) {
      flags.push({
        type: 'SKILL_GAP',
        severity: 'MEDIUM',
        title: `Partial Skill Match on ${a.backlogItemId}`,
        description: `Assigned with a ${a.skillMatchScore}% skill match score. Consider pairing or code review.`,
        referenceId: a.backlogItemId,
      });
    }
  });

  employees.forEach((emp) => {
    const hrs = used[emp.id] || 0;
    if (hrs > emp.maxCapacityHours + 0.01) {
      const pct = emp.maxCapacityHours > 0 ? Math.round((hrs / emp.maxCapacityHours) * 100) : 100;
      flags.push({
        type: 'OVERLOADED_MEMBER',
        severity: 'HIGH',
        title: `${emp.name} is Overloaded`,
        description: `Allocated ${hrs.toFixed(1)} / ${emp.maxCapacityHours.toFixed(1)} hrs (${pct}%). Reassign a task to rebalance workload.`,
        referenceId: emp.id,
      });
    }
  });

  unassignedIds.forEach((taskId) => {
    const task = backlogMap[taskId];
    flags.push({
      type: 'UNASSIGNED_TASK',
      severity: task?.priority === 'High' ? 'HIGH' : 'MEDIUM',
      title: `Unassigned: ${task?.title || taskId}`,
      description: `Deferred to preserve the ${bufferPct}% sprint capacity buffer.`,
      referenceId: taskId,
    });
  });

  allocations.forEach((a) => {
    const task = backlogMap[a.backlogItemId];
    (task?.dependencies || []).forEach((depId) => {
      if (depId && !assignedIds.has(depId)) {
        flags.push({
          type: 'DEPENDENCY_RISK',
          severity: 'HIGH',
          title: `Dependency Risk: ${a.backlogItemId} needs ${depId}`,
          description: `Task ${a.backlogItemId} depends on ${depId}, which is not scheduled in this sprint.`,
          referenceId: a.backlogItemId,
        });
      }
    });
  });

  const totalCap = employees.reduce((s, e) => s + Number(e.maxCapacityHours || 0), 0);
  const effCap = totalCap * (1 - bufferPct / 100);
  const totalUsed = Object.values(used).reduce((s, v) => s + v, 0);
  if (totalUsed > effCap + 0.01) {
    flags.push({
      type: 'BUFFER_EXCEEDED',
      severity: 'MEDIUM',
      title: 'Sprint Buffer Eroded',
      description: `Allocated ${totalUsed.toFixed(1)} hrs exceeds the ${effCap.toFixed(1)} hr target (${bufferPct}% buffer).`,
      referenceId: 'SPRINT',
    });
  }

  return flags;
}

export function generateLocalSprintPlan({
  employees,
  backlogItems,
  sprintName,
  sprintGoal,
  durationWeeks = 2,
  bufferPercentage = 15,
  sprintNumber = 1,
}) {
  const totalCap = employees.reduce((s, e) => s + Number(e.maxCapacityHours || 0), 0);
  const effCap = Math.round(totalCap * (1 - bufferPercentage / 100) * 10) / 10;

  const remaining = {};
  employees.forEach((e) => {
    remaining[e.id] = Number(e.maxCapacityHours || 0);
  });

  const prioRank = (p) => (p === 'High' ? 0 : p === 'Medium' ? 1 : 2);
  const ordered = [...backlogItems].sort((a, b) => {
    const pr = prioRank(a.priority) - prioRank(b.priority);
    if (pr !== 0) return pr;
    const depDiff = (a.dependencies?.length || 0) - (b.dependencies?.length || 0);
    if (depDiff !== 0) return depDiff;
    return b.estimatedHours - a.estimatedHours;
  });

  const expFit = (level, priority) => {
    const high = priority === 'High';
    if (level === 'Senior') return high ? 1.0 : 0.75;
    if (level === 'Mid') return high ? 0.65 : 0.9;
    return high ? 0.25 : 0.75;
  };

  const sprintId = `SPR-${Math.random().toString(36).slice(2, 8).toUpperCase()}`;
  const allocations = [];
  const unassignedTaskIds = [];
  const unassignedTasks = [];
  let allocatedTotal = 0;
  let totalPoints = 0;

  for (const task of ordered) {
    if (allocatedTotal + task.estimatedHours > effCap + 0.01) {
      unassignedTaskIds.push(task.id);
      unassignedTasks.push(task);
      continue;
    }

    let bestEmp = null;
    let bestComposite = -Infinity;
    let bestMatch = null;

    for (const emp of employees) {
      const rem = remaining[emp.id];
      if (rem < task.estimatedHours - 0.01) continue;
      const match = scoreEmployeeForTask(emp, task);
      const ratio = emp.maxCapacityHours > 0 ? rem / emp.maxCapacityHours : 0;
      const composite = match.score * 0.65 + expFit(emp.experienceLevel, task.priority) * 20 + ratio * 15;
      if (composite > bestComposite) {
        bestComposite = composite;
        bestEmp = emp;
        bestMatch = match;
      }
    }

    if (!bestEmp) {
      unassignedTaskIds.push(task.id);
      unassignedTasks.push(task);
      continue;
    }

    const before = remaining[bestEmp.id];
    const after = Math.max(0, before - task.estimatedHours);
    remaining[bestEmp.id] = after;
    allocatedTotal += task.estimatedHours;
    totalPoints += Number(task.storyPoints || 0);

    allocations.push({
      id: `ALC-${Math.random().toString(36).slice(2, 8).toUpperCase()}`,
      sprintId,
      backlogItemId: task.id,
      taskTitle: task.title,
      taskDescription: task.description,
      priority: task.priority,
      requiredSkills: task.requiredSkills || [],
      dependencies: task.dependencies || [],
      assignedEmployeeId: bestEmp.id,
      assignedEmployeeName: bestEmp.name,
      assignedEmployeeRole: bestEmp.role,
      assignedEmployeeAvatarColor: bestEmp.avatarColor || '#6366f1',
      estimatedHours: task.estimatedHours,
      storyPoints: task.storyPoints || 0,
      allocationReason: `Assigned to ${bestEmp.name} (${bestEmp.experienceLevel} ${bestEmp.role}) because ${bestMatch.explanation} and had ${before.toFixed(1)}/${bestEmp.maxCapacityHours.toFixed(1)} hrs remaining capacity (leaves ${after.toFixed(1)} hrs free).`,
      skillMatchScore: bestMatch.score,
      status: 'TODO',
      manuallyOverridden: false,
      previousEmployeeId: null,
    });
  }

  const backlogMap = Object.fromEntries(backlogItems.map((b) => [b.id, b]));
  const riskFlags = computeRiskFlagsLocal(employees, backlogMap, allocations, unassignedTaskIds, bufferPercentage);

  const highTitles = allocations.filter((a) => a.priority === 'High').slice(0, 2).map((a) => a.taskTitle);
  const resolvedGoal =
    sprintGoal?.trim() ||
    (highTitles.length
      ? `Deliver core milestones including ${highTitles.join(' and ')} within ${durationWeeks} weeks with balanced team workload.`
      : `Complete ${allocations.length} prioritized backlog items within ${durationWeeks} weeks while preserving a ${bufferPercentage}% buffer.`);

  const promptPreview = `Generate a ${durationWeeks}-week sprint plan for ${employees.length} team members (${totalCap}h total, ${effCap}h effective with ${bufferPercentage}% buffer) across ${backlogItems.length} backlog items.`;

  const resolvedName = sprintName?.trim() || `Sprint ${sprintNumber} (${durationWeeks}w)`;
  const summaryText = `Planned ${allocations.length} of ${backlogItems.length} tasks (${allocatedTotal.toFixed(1)} / ${effCap.toFixed(1)} hrs effective capacity, ${bufferPercentage}% buffer reserved).`;

  const aiJson = {
    sprint_name: resolvedName,
    sprint_goal: resolvedGoal,
    allocations: allocations.map((a) => ({
      task_id: a.backlogItemId,
      task_title: a.taskTitle,
      assigned_employee_id: a.assignedEmployeeId,
      assigned_employee_name: a.assignedEmployeeName,
      estimated_hours: a.estimatedHours,
      allocation_reason: a.allocationReason,
    })),
    team_utilization: employees.map((emp) => {
      const used = Math.round((emp.maxCapacityHours - remaining[emp.id]) * 10) / 10;
      const pct = emp.maxCapacityHours > 0 ? Math.round((used / emp.maxCapacityHours) * 100) : 0;
      return {
        employee_id: emp.id,
        employee_name: emp.name,
        allocated_hours: used,
        max_capacity_hours: emp.maxCapacityHours,
        utilization_percentage: pct,
      };
    }),
    unassigned_tasks: unassignedTaskIds.map((id) => ({
      task_id: id,
      reason: `Deferred to preserve the ${bufferPercentage}% sprint capacity buffer.`,
    })),
    risks_and_warnings: riskFlags.map((f) => f.description),
  };

  return {
    id: sprintId,
    name: resolvedName,
    goal: resolvedGoal,
    durationWeeks,
    bufferPercentage,
    totalTeamCapacity: Math.round(totalCap * 10) / 10,
    effectiveCapacity: effCap,
    totalAllocatedHours: Math.round(allocatedTotal * 10) / 10,
    totalStoryPoints: totalPoints,
    aiProviderUsed: 'demo-heuristic',
    aiModelUsed: 'scrum-allocation-engine-v1',
    aiSummary: summaryText,
    allocations,
    unassignedTaskIds,
    unassignedTasks,
    riskFlags,
    teamMembers: employees,
    rawPrompt: promptPreview,
    rawAiResponse: JSON.stringify(aiJson, null, 2),
    createdAt: new Date().toISOString(),
  };
}
