import React from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider, useAuth } from './hooks/useAuth';
import LoginPage       from './pages/LoginPage';
import RegisterPage    from './pages/RegisterPage';
import HomePage        from './pages/HomePage';
import RestaurantPage  from './pages/RestaurantPage';
import OrdersPage      from './pages/OrdersPage';
import OrderDetailPage from './pages/OrderDetailPage';

function PrivateRoute({ children }: { children: React.ReactNode }) {
  const { isAuthenticated } = useAuth();
  return isAuthenticated ? <>{children}</> : <Navigate to="/login" replace />;
}

function AppRoutes() {
  const { isAuthenticated } = useAuth();
  return (
    <Routes>
      <Route path="/login"          element={isAuthenticated ? <Navigate to="/" /> : <LoginPage />} />
      <Route path="/register"       element={isAuthenticated ? <Navigate to="/" /> : <RegisterPage />} />
      <Route path="/"               element={<PrivateRoute><HomePage /></PrivateRoute>} />
      <Route path="/restaurant/:id" element={<PrivateRoute><RestaurantPage /></PrivateRoute>} />
      <Route path="/orders"         element={<PrivateRoute><OrdersPage /></PrivateRoute>} />
      <Route path="/orders/:id"     element={<PrivateRoute><OrderDetailPage /></PrivateRoute>} />
      <Route path="*"               element={<Navigate to="/" />} />
    </Routes>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <AppRoutes />
      </BrowserRouter>
    </AuthProvider>
  );
}
