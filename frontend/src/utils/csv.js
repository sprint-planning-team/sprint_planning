export function parseCsvLine(line) {
  const fields = [];
  let cur = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (ch === '"') {
      if (inQuotes && line[i + 1] === '"') {
        cur += '"';
        i++;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (ch === ',' && !inQuotes) {
      fields.push(cur);
      cur = '';
    } else {
      cur += ch;
    }
  }
  fields.push(cur);
  return fields;
}

export function parseEmployeesFromCsv(text) {
  const lines = text.replace(/\r\n/g, '\n').replace(/\r/g, '\n').split('\n').filter((l) => l.trim());
  const out = [];
  const errors = [];
  lines.forEach((line, idx) => {
    if (idx === 0 && line.toLowerCase().includes('name') && line.toLowerCase().includes('role')) return;
    const cols = parseCsvLine(line);
    if (cols.length < 5) {
      errors.push(`Row ${idx + 1}: expected id,name,role,experience_level,max_capacity_hours,skills`);
      return;
    }
    const maxCap = Number(cols[4]);
    if (Number.isNaN(maxCap)) {
      errors.push(`Row ${idx + 1}: invalid max_capacity_hours "${cols[4]}"`);
      return;
    }
    const skills = (cols[5] || '')
      .split(/[;|]/)
      .map((s) => s.trim())
      .filter(Boolean)
      .map((token) => {
        const [name, level] = token.split(':');
        return { name: (name || '').trim(), level: (level || 'Intermediate').trim() };
      });
    out.push({
      id: cols[0].trim(),
      name: cols[1].trim(),
      role: cols[2].trim(),
      experienceLevel: cols[3].trim() || 'Mid',
      maxCapacityHours: maxCap,
      skills,
    });
  });
  return { records: out, errors };
}

export function parseBacklogFromCsv(text) {
  const lines = text.replace(/\r\n/g, '\n').replace(/\r/g, '\n').split('\n').filter((l) => l.trim());
  const out = [];
  const errors = [];
  lines.forEach((line, idx) => {
    if (idx === 0 && line.toLowerCase().includes('title') && line.toLowerCase().includes('priority')) return;
    const cols = parseCsvLine(line);
    if (cols.length < 6) {
      errors.push(`Row ${idx + 1}: expected id,title,description,priority,required_skills,estimated_hours,story_points,dependencies`);
      return;
    }
    const hours = Number(cols[5]);
    if (Number.isNaN(hours)) {
      errors.push(`Row ${idx + 1}: invalid estimated_hours "${cols[5]}"`);
      return;
    }
    const requiredSkills = (cols[4] || '').split(/[;|]/).map((s) => s.trim()).filter(Boolean);
    const storyPoints = cols[6] ? Number(cols[6]) : Math.max(1, Math.round(hours / 3));
    const dependencies = (cols[7] || '').split(/[;|]/).map((s) => s.trim()).filter(Boolean);
    out.push({
      id: cols[0].trim(),
      title: cols[1].trim(),
      description: cols[2].trim(),
      priority: cols[3].trim() || 'Medium',
      requiredSkills,
      estimatedHours: hours,
      storyPoints: Number.isNaN(storyPoints) ? 3 : storyPoints,
      dependencies,
      status: 'READY',
    });
  });
  return { records: out, errors };
}

function escapeCsv(val) {
  const str = String(val ?? '');
  if (str.includes(',') || str.includes('"') || str.includes('\n')) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

export function sprintToCsv(sprint) {
  const header = [
    'sprint_id',
    'sprint_name',
    'task_id',
    'task_title',
    'priority',
    'assigned_employee_id',
    'assigned_employee_name',
    'role',
    'estimated_hours',
    'story_points',
    'skill_match_score',
    'status',
    'manually_overridden',
    'allocation_reason',
  ].join(',');
  const rows = (sprint.allocations || []).map((a) =>
    [
      sprint.id,
      sprint.name,
      a.backlogItemId,
      a.taskTitle,
      a.priority,
      a.assignedEmployeeId,
      a.assignedEmployeeName,
      a.assignedEmployeeRole,
      a.estimatedHours,
      a.storyPoints,
      a.skillMatchScore,
      a.status,
      a.manuallyOverridden,
      a.allocationReason,
    ]
      .map(escapeCsv)
      .join(',')
  );
  return [header, ...rows].join('\n');
}

export function downloadFile(filename, content, mimeType) {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}
