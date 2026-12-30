import { useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Bot, LogOut, PlayCircle, Swords } from 'lucide-react';
import { useRoom } from '@/hooks/useRoom';
import { useAuthStore } from '@/stores/useAuthStore';
import { useToastStore } from '@/stores/useToastStore';
import { apiClient, errorMessage, isApiError } from '@/lib/api';
import { Container } from '@/components/ui/Container';
import { Card, CardBody, CardHeader } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Modal } from '@/components/ui/Modal';
import { Spinner } from '@/components/ui/Spinner';
import { ColorPicker } from '@/components/rooms/ColorPicker';
import { BotLevelPicker } from '@/components/rooms/BotLevelPicker';
import { RoomMemberList } from '@/components/rooms/RoomMemberList';
import { RoomChat } from '@/components/rooms/RoomChat';
import type { ArmyColor, BotLevel, RoomDetail, StartMatchResponse } from '@/types/api';

/** Contract §4: a match takes 3 to 6 members (humans + bots). */
const MIN_PLAYERS = 3;
const MAX_PLAYERS = 6;

export default function RoomPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { roomId } = useParams<{ roomId: string }>();
  const toast = useToastStore((s) => s.push);
  const currentUser = useAuthStore((s) => s.currentUser);

  const { data: room, isLoading, error } = useRoom(roomId);
  const [leaveOpen, setLeaveOpen] = useState(false);
  const [botLevel, setBotLevel] = useState<BotLevel>('MEDIUM');

  const setRoom = (detail: RoomDetail) => queryClient.setQueryData(['room', roomId], detail);
  const reportError = (err: unknown) => {
    // The interceptor already reported a lost connection.
    if (isApiError(err) && err.code === 'NETWORK_ERROR') return;
    toast({ variant: 'error', title: errorMessage(err, t('common.error')) });
  };

  const meMember = useMemo(
    () => room?.members.find((m) => m.userId === currentUser?.id),
    [room, currentUser],
  );
  const isHost = !!room && !!currentUser && room.hostUserId === currentUser.id;
  const takenColors = useMemo(
    () => room?.members.flatMap((m) => (m.color ? [m.color] : [])) ?? [],
    [room],
  );

  // Members other than the one who pressed "Iniciar partida" follow the match
  // when it appears (the MATCH_STARTED event does the same, sooner, in useRoom).
  // A match that already existed when the page opened only gets a button.
  const activeMatchId = room?.activeMatchId ?? null;
  const sawRoomWithoutMatch = useRef(false);
  useEffect(() => {
    if (!room) return;
    if (!activeMatchId) {
      sawRoomWithoutMatch.current = true;
    } else if (sawRoomWithoutMatch.current) {
      navigate(`/matches/${activeMatchId}`);
    }
  }, [room, activeMatchId, navigate]);

  const colorMutation = useMutation({
    mutationFn: async (color: ArmyColor) => {
      const { data } = await apiClient.patch<RoomDetail>(`/rooms/${roomId}/members/me`, { color });
      return data;
    },
    onSuccess: setRoom,
    onError: reportError,
  });

  const addBotMutation = useMutation({
    mutationFn: async (level: BotLevel) => {
      const { data } = await apiClient.post<RoomDetail>(`/rooms/${roomId}/bots`, { level });
      return data;
    },
    onSuccess: setRoom,
    onError: reportError,
  });

  const removeBotMutation = useMutation({
    mutationFn: async (userId: string) => {
      const { data } = await apiClient.delete<RoomDetail>(`/rooms/${roomId}/bots/${userId}`);
      return data;
    },
    onSuccess: setRoom,
    onError: reportError,
  });

  const startMutation = useMutation({
    mutationFn: async () => {
      const { data } = await apiClient.post<StartMatchResponse>(`/rooms/${roomId}/start`);
      return data;
    },
    onSuccess: ({ matchId }) => navigate(`/matches/${matchId}`),
    onError: reportError,
  });

  const joinMutation = useMutation({
    mutationFn: async () => {
      const password = room?.hasPassword
        ? (window.prompt(t('lobby.password_required')) ?? undefined)
        : undefined;
      const { data } = await apiClient.post<RoomDetail>(`/rooms/${roomId}/join`, { password });
      return data;
    },
    onSuccess: setRoom,
    onError: reportError,
  });

  const leaveMutation = useMutation({
    mutationFn: async () => {
      await apiClient.post(`/rooms/${roomId}/leave`);
    },
    onSuccess: () => navigate('/lobby'),
    onError: reportError,
  });

  if (isLoading) {
    return (
      <div className="grid place-items-center py-20">
        <Spinner size="lg" />
      </div>
    );
  }

  if (!room) {
    const httpStatus = isApiError(error) ? error.httpStatus : 0;
    const message = httpStatus === 403 ? t('room.no_access') : t('room.not_found_title');
    return (
      <Container className="py-20 text-center">
        <p className="mb-4 text-lg text-table-100">{message}</p>
        <Button onClick={() => navigate('/lobby')}>{t('room.not_found_back')}</Button>
      </Container>
    );
  }

  const memberCount = room.members.length;
  const isOpen = room.status === 'OPEN' || room.status === 'FULL';
  const roomIsFull = memberCount >= Math.min(room.maxPlayers, MAX_PLAYERS);
  const enoughPlayers = memberCount >= MIN_PLAYERS;
  const canStart = isOpen && enoughPlayers && memberCount <= MAX_PLAYERS;
  const matchInProgress = room.status === 'IN_PROGRESS';

  return (
    <Container size="full" className="py-4">
      <div className="grid gap-4 lg:grid-cols-3">
        <section className="lg:col-span-2">
          <Card>
            <CardHeader>
              <h1 className="break-words font-serif text-2xl text-army-white" data-testid="room-title">
                {room.name}
              </h1>
              <p className="mt-0.5 text-sm text-table-200">
                {t('room.players_count', { count: memberCount, max: room.maxPlayers })}
              </p>
            </CardHeader>

            <CardBody className="space-y-6">
              {activeMatchId && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-army-yellow/50 bg-army-yellow/10 p-3">
                  <p className="text-sm text-army-white">
                    {matchInProgress ? t('room.match_in_progress') : t('room.match_finished')}
                  </p>
                  <Button
                    data-testid="go-to-match"
                    size="lg"
                    onClick={() => navigate(`/matches/${activeMatchId}`)}
                    leftIcon={<Swords className="h-5 w-5" />}
                  >
                    {t('room.go_to_match')}
                  </Button>
                </div>
              )}

              <div>
                <h2 className="mb-2 text-sm font-semibold uppercase tracking-wide text-table-200">
                  {t('room.members')}
                </h2>
                <RoomMemberList
                  members={room.members}
                  currentUserId={currentUser?.id}
                  hostUserId={room.hostUserId}
                  onRemoveBot={
                    isHost && isOpen ? (userId) => removeBotMutation.mutate(userId) : undefined
                  }
                  removingBotId={removeBotMutation.isPending ? removeBotMutation.variables : null}
                />
                {isHost && isOpen && (
                  <div className="mt-3 space-y-3">
                    {!roomIsFull && (
                      <BotLevelPicker
                        value={botLevel}
                        onChange={setBotLevel}
                        disabled={addBotMutation.isPending}
                      />
                    )}
                    <div className="flex flex-wrap items-center gap-3">
                      <Button
                        data-testid="add-bot"
                        variant="secondary"
                        size="lg"
                        onClick={() => addBotMutation.mutate(botLevel)}
                        disabled={roomIsFull}
                        loading={addBotMutation.isPending}
                        leftIcon={<Bot className="h-5 w-5" />}
                      >
                        {t('room.add_bot')}
                      </Button>
                      {roomIsFull && <p className="text-sm text-table-200">{t('room.room_full')}</p>}
                    </div>
                  </div>
                )}
              </div>

              {!meMember && isOpen && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-table-600 bg-table-900 p-3">
                  <p className="text-sm text-table-100">{t('room.not_member')}</p>
                  <Button
                    data-testid="join-room"
                    size="lg"
                    onClick={() => joinMutation.mutate()}
                    disabled={roomIsFull}
                    loading={joinMutation.isPending}
                  >
                    {roomIsFull ? t('lobby.full') : t('room.join_room')}
                  </Button>
                </div>
              )}

              {meMember && isOpen && (
                <div>
                  <h2 className="mb-2 text-sm font-semibold uppercase tracking-wide text-table-200">
                    {t('room.color_picker_title')}
                  </h2>
                  <ColorPicker
                    selectedColor={meMember.color ?? null}
                    takenColors={takenColors}
                    onSelect={(c) => colorMutation.mutate(c)}
                    disabled={colorMutation.isPending}
                  />
                </div>
              )}

              <footer className="space-y-3 border-t border-table-700 pt-4">
                {isOpen && !enoughPlayers && (
                  <p
                    data-testid="start-hint"
                    className="rounded-md border border-yellow-600/60 bg-yellow-900/30 px-3 py-2 text-sm text-yellow-100"
                  >
                    {isHost ? t('room.need_players_host') : t('room.need_players')}
                  </p>
                )}
                <div className="flex flex-wrap items-center gap-3">
                  {isOpen &&
                    (isHost ? (
                      <Button
                        data-testid="start-match"
                        size="lg"
                        onClick={() => startMutation.mutate()}
                        disabled={!canStart}
                        loading={startMutation.isPending}
                        leftIcon={<PlayCircle className="h-5 w-5" />}
                      >
                        {t('room.start_match')}
                      </Button>
                    ) : (
                      <p className="text-sm text-table-200">{t('room.waiting_host')}</p>
                    ))}
                  <Button
                    variant="ghost"
                    size="lg"
                    className="ml-auto"
                    onClick={() => (isOpen && meMember ? setLeaveOpen(true) : navigate('/lobby'))}
                    leftIcon={<LogOut className="h-4 w-4" />}
                  >
                    {isOpen && meMember ? t('room.leave_room') : t('room.not_found_back')}
                  </Button>
                </div>
              </footer>
            </CardBody>
          </Card>
        </section>

        <aside className="lg:col-span-1">
          <Card className="h-96 overflow-hidden lg:h-[70vh]">
            {roomId && <RoomChat roomId={roomId} currentUserId={currentUser?.id} />}
          </Card>
        </aside>
      </div>

      <Modal
        open={leaveOpen}
        onClose={() => setLeaveOpen(false)}
        title={t('room.leave_confirm_title')}
        description={t('room.leave_confirm_message')}
        size="sm"
      >
        <div className="flex justify-end gap-2">
          <Button variant="ghost" onClick={() => setLeaveOpen(false)}>
            {t('common.cancel')}
          </Button>
          <Button
            variant="danger"
            onClick={() => leaveMutation.mutate()}
            loading={leaveMutation.isPending}
          >
            {t('room.leave_confirm_action')}
          </Button>
        </div>
      </Modal>
    </Container>
  );
}
