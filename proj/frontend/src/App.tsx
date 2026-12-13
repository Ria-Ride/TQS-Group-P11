import { Navigate, Route, Routes } from "react-router";
import { AppShell } from "./components/AppShell";
import { AdminUsersPage } from "./pages/AdminUsersPage";
import { BuyPassPage } from "./pages/BuyPassPage";
import { ClientPage } from "./pages/ClientPage";
import { FleetPage } from "./pages/FleetPage";
import { HomePage } from "./pages/HomePage";
import { KpiPage } from "./pages/KpiPage";
import { LoginPage } from "./pages/LoginPage";
import { MyBookingsPage } from "./pages/MyBookingsPage";
import { OperatorDashboardPage } from "./pages/OperatorDashboardPage";
import { RegisterPage } from "./pages/RegisterPage";
import { SearchPage } from "./pages/SearchPage";
import { TechnicianTicketsPage } from "./pages/TechnicianTicketsPage";
import { TicketsPage } from "./pages/TicketsPage";

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route element={<AppShell />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/vehicles/search" element={<SearchPage />} />
        <Route path="/passes/buy" element={<BuyPassPage />} />
        <Route path="/bookings" element={<MyBookingsPage />} />
        <Route path="/client" element={<ClientPage />} />
        <Route path="/client/kpis" element={<KpiPage />} />
        <Route path="/admin/users" element={<AdminUsersPage />} />
        <Route path="/operator/dashboard" element={<OperatorDashboardPage />} />
        <Route path="/operator/fleet" element={<FleetPage />} />
        <Route path="/operator/tickets" element={<TicketsPage />} />
        <Route path="/technician/tickets" element={<TechnicianTicketsPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
