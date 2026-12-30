/**
 * 审批设计器远程搜索：审批人/加签人使用审批目录用户，候选组/抄送组使用审批目录角色。
 * 目录接口返回 snake_case（id/display_name/name 等），统一映射为 select 选项。
 */
import { ref } from 'vue';
import type { Ref } from 'vue';
import { approvalApi, type ApprovalRow } from '@/api/approval';

export interface RemoteOption {
  label: string;
  value: string;
}

export interface RemoteSearch {
  options: Ref<RemoteOption[]>;
  remoteMethod: (keyword: string) => Promise<void>;
  select: (values: string[]) => void;
}

function userOptions(rows: ApprovalRow[]): RemoteOption[] {
  return rows
    .filter((row) => row.id !== undefined && row.id !== null)
    .map((row) => {
      const id = String(row.id);
      const name = String(row.display_name ?? row.displayName ?? row.username ?? id);
      const username = String(row.username ?? '');
      return { label: username && username !== name ? `${name}(${username})` : name, value: id };
    });
}

function roleOptions(rows: ApprovalRow[]): RemoteOption[] {
  return rows
    .filter((row) => row.id !== undefined && row.id !== null)
    .map((row) => ({ label: String(row.name ?? row.role_name ?? row.code ?? row.id), value: String(row.id) }));
}

/** 已选项钉住：远程下拉选中后重新搜索时不丢失当前显示文案。 */
function createSticky(options: Ref<RemoteOption[]>) {
  const pinned = new Map<string, RemoteOption>();
  const merge = (list: RemoteOption[]): RemoteOption[] => {
    if (!pinned.size) return list;
    const merged = [...list];
    for (const [value, option] of pinned) {
      if (!merged.some((item) => item.value === value)) merged.unshift(option);
    }
    return merged;
  };
  return {
    merge,
    pin: (values: string[]) => {
      for (const value of values) {
        const found = options.value.find((item) => item.value === value);
        pinned.set(value, found ?? { label: value, value });
      }
    },
    resolve: (resolved: RemoteOption[]) => {
      for (const option of resolved) pinned.set(option.value, option);
    },
  };
}

export function useUserRemoteSearch(initial: string[] = []): RemoteSearch {
  const options = ref<RemoteOption[]>([]);
  const sticky = createSticky(options);
  let searched = false;
  const apply = (rows: ApprovalRow[]): void => {
    const mapped = userOptions(rows);
    options.value = sticky.merge(mapped);
  };
  if (initial.length) {
    approvalApi.directoryUsers('', 100)
      .then((rows) => {
        const resolved = userOptions(rows).filter((option) => initial.includes(option.value));
        sticky.resolve(resolved);
        if (!searched) options.value = sticky.merge(resolved);
      })
      .catch(() => undefined);
  }
  return {
    options,
    remoteMethod: async (keyword: string) => {
      searched = true;
      try {
        apply(await approvalApi.directoryUsers(keyword, 50));
      } catch {
        // 目录暂无权限或服务不可用时保留已钉选项。
      }
    },
    select: (values: string[]) => {
      if (!values.length) return;
      sticky.pin(values);
      options.value = sticky.merge(options.value);
    },
  };
}

export function useRoleRemoteSearch(initial: string[] = []): RemoteSearch {
  const options = ref<RemoteOption[]>([]);
  const sticky = createSticky(options);
  let searched = false;
  if (initial.length) {
    approvalApi.directoryRoles()
      .then((rows) => {
        const resolved = roleOptions(rows).filter((option) => initial.includes(option.value));
        sticky.resolve(resolved);
        if (!searched) options.value = sticky.merge(resolved);
      })
      .catch(() => undefined);
  }
  return {
    options,
    remoteMethod: async () => {
      searched = true;
      try {
        options.value = sticky.merge(roleOptions(await approvalApi.directoryRoles()));
      } catch {
        // 目录暂无权限时保留已钉选项。
      }
    },
    select: (values: string[]) => {
      if (!values.length) return;
      sticky.pin(values);
      options.value = sticky.merge(options.value);
    },
  };
}
