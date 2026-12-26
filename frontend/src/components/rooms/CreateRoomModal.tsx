import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Eye, EyeOff } from 'lucide-react';
import { Modal } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Label } from '@/components/ui/Label';
import { apiClient, errorMessage, isApiError } from '@/lib/api';
import { useToastStore } from '@/stores/useToastStore';
import type { CreateRoomRequest, RoomDetail } from '@/types/api';

/** Contract §4: `maxPlayers` 3 to 6. */
const PLAYER_OPTIONS = [3, 4, 5, 6] as const;
const NAME_MIN = 3;
const NAME_MAX = 40;

interface CreateRoomValues {
  name: string;
  maxPlayers: number;
  password: string;
}

interface Props {
  open: boolean;
  onClose(): void;
  /** Prefilled room name, so creating a room on a phone is one tap. */
  defaultName?: string;
}

export function CreateRoomModal({ open, onClose, defaultName = '' }: Props) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const toast = useToastStore((s) => s.push);
  const [showPassword, setShowPassword] = useState(false);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<CreateRoomValues>({
    defaultValues: { name: defaultName, maxPlayers: 6, password: '' },
  });

  useEffect(() => {
    if (open) reset({ name: defaultName.slice(0, NAME_MAX), maxPlayers: 6, password: '' });
  }, [open, defaultName, reset]);

  const createMutation = useMutation({
    mutationFn: async (input: CreateRoomRequest) => {
      const { data } = await apiClient.post<RoomDetail>('/rooms', input);
      return data;
    },
  });

  const onSubmit = async (values: CreateRoomValues) => {
    try {
      const created = await createMutation.mutateAsync({
        name: values.name.trim(),
        maxPlayers: Number(values.maxPlayers),
        password: values.password || undefined,
      });
      void queryClient.invalidateQueries({ queryKey: ['rooms', 'open'] });
      queryClient.setQueryData(['room', created.id], created);
      onClose();
      navigate(`/rooms/${created.id}`);
    } catch (err) {
      if (!isApiError(err) || err.code !== 'NETWORK_ERROR') {
        toast({ variant: 'error', title: errorMessage(err, t('create_room.errors.generic')) });
      }
    }
  };

  return (
    <Modal open={open} onClose={onClose} title={t('create_room.title')} size="md">
      <form noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-4">
        <div>
          <Label htmlFor="room-name" required>
            {t('create_room.name_label')}
          </Label>
          <Input
            id="room-name"
            data-testid="room-name"
            placeholder={t('create_room.name_placeholder')}
            maxLength={NAME_MAX}
            error={!!errors.name}
            aria-describedby={errors.name ? 'room-name-err' : undefined}
            className="h-11 text-base"
            {...register('name', {
              validate: (v) => {
                const len = v.trim().length;
                return len >= NAME_MIN && len <= NAME_MAX;
              },
            })}
          />
          {errors.name && (
            <p id="room-name-err" role="alert" className="mt-1 text-xs text-red-400">
              {t('create_room.errors.name_min')}
            </p>
          )}
        </div>

        <div>
          <Label htmlFor="room-max">{t('create_room.max_players_label')}</Label>
          <select
            id="room-max"
            data-testid="room-max-players"
            className="block h-11 w-full rounded-md border border-table-600 bg-table-800 px-3 text-base text-army-white focus:border-army-red focus:outline-none focus-visible:ring-2 focus-visible:ring-army-red"
            {...register('maxPlayers', { valueAsNumber: true })}
          >
            {PLAYER_OPTIONS.map((n) => (
              <option key={n} value={n}>
                {n}
              </option>
            ))}
          </select>
          <p className="mt-1 text-xs text-table-300">{t('create_room.max_players_help')}</p>
        </div>

        <div>
          <Label htmlFor="room-password">{t('create_room.password_label')}</Label>
          <div className="relative">
            <Input
              id="room-password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="off"
              placeholder={t('create_room.password_placeholder')}
              error={!!errors.password}
              className="h-11 pr-11 text-base"
              {...register('password', {
                validate: (v) => !v || (v.length >= 4 && v.length <= 32),
              })}
            />
            <button
              type="button"
              onClick={() => setShowPassword((v) => !v)}
              className="absolute right-1 top-1/2 -translate-y-1/2 rounded p-2 text-table-300 hover:bg-table-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-army-red"
              aria-label={
                showPassword ? t('create_room.hide_password') : t('create_room.show_password')
              }
            >
              {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </button>
          </div>
          {errors.password && (
            <p role="alert" className="mt-1 text-xs text-red-400">
              {t('create_room.errors.password_length')}
            </p>
          )}
        </div>

        <div className="flex justify-end gap-2 pt-2">
          <Button type="button" variant="ghost" size="lg" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            type="submit"
            size="lg"
            data-testid="room-create-submit"
            loading={createMutation.isPending}
          >
            {createMutation.isPending ? t('create_room.creating') : t('create_room.submit')}
          </Button>
        </div>
      </form>
    </Modal>
  );
}
